package com.kaiyun.modules.auth.controller;

import com.kaiyun.common.web.Result;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminFeature;
import com.kaiyun.modules.auth.service.AdminModules;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.DataScope;
import com.kaiyun.modules.cases.service.SettlementExportService;
import lombok.Data;
import lombok.Value;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/admin/permissions")
public class AdminPermissionController {
    private final AdminPermissionService permissions;

    private final SettlementExportService options;

    public AdminPermissionController(AdminPermissionService permissions, SettlementExportService options) {
        this.options = options;
        this.permissions = permissions;
    }

    /** 供超级管理员查看管理员账号与有效权限，包括主超级管理员的固定授权。 */
    @GetMapping
    public Result<List<AdminPermissionService.Grant>> list(HttpServletRequest request) {
        return Result.success(permissions.list(request));
    }

    /** 全范围超级管理员为账号选择公司或项目时复用结算筛选目录。 */
    @GetMapping("/scopes")
    public Result<List<SettlementExportService.ProjectOption>> scopes(HttpServletRequest request) {
        if (!permissions.requireAdmin(request).isSuperAdmin()) throw new BusinessException(403, "需要超级管理员权限");
        DataScope.current().requireAll();
        return Result.success(options.options());
    }

    /** 返回功能开关目录及前置权限，供管理端构建权限编辑表单。 */
    @GetMapping("/features")
    public Result<List<FeatureOption>> features(HttpServletRequest request) {
        permissions.requireAdmin(request);
        return Result.success(Arrays.stream(AdminFeature.values())
                .map(feature -> new FeatureOption(feature, feature.getModule(), feature.getLabel(),
                        feature.getRequires()))
                .collect(Collectors.toList()));
    }

    /** 按手机号创建或更新管理员账号，处理模块与子权限开关，并记录授权操作。 */
    @PutMapping("/{phone}")
    @Audited(AuditAction.ADMIN_GRANT)
    public Result<Void> grant(@PathVariable String phone, @RequestBody GrantRequest input, HttpServletRequest request) {
        permissions.grant(request, phone, input.getModules(), input.isPolicyTransfer(), input.isUiManagement(),
                input.getAdminPassword(), input.isSuperAdmin(), input.isCreateOnly(), input.getFeatures(), input.getDataScope());
        PlatformOperationLog.result(request, "管理员/" + phone, null, null);
        AdminModules modules = input.isSuperAdmin() ? AdminModules.ALL : input.getModules();
        PlatformOperationLog.details(request, (input.isCreateOnly() ? "新增管理员" : "保存账号权限")
                + "；超级管理员=" + input.isSuperAdmin()
                + "；数据统计=" + modules.isDashboard() + "；案件=" + modules.isCases()
                + "；保单=" + modules.isPolicy() + "；项目=" + modules.isProject()
                + "；平台=" + modules.isPlatform() + "；用户=" + modules.isUsers()
                + "；功能权限=" + (input.isSuperAdmin() ? "全部"
                        : input.getFeatures() == null ? "沿用模块授权" : "提交 " + input.getFeatures().size() + " 项")
                + "；数据范围=" + (input.getDataScope() == null ? "沿用" : input.getDataScope())
                + "；设置密码=" + (input.getAdminPassword() != null && !input.getAdminPassword().isEmpty()));
        return Result.success();
    }

    /** 撤销指定管理员账号，后续请求将无法继续使用该账号的会话。 */
    @DeleteMapping("/{phone}")
    @Audited(AuditAction.ADMIN_REVOKE)
    public Result<Void> revoke(@PathVariable String phone, HttpServletRequest request) {
        permissions.revoke(request, phone);
        PlatformOperationLog.result(request, "管理员/" + phone, null, null);
        return Result.success();
    }

    @Data
    public static class GrantRequest {
        private AdminModules modules;
        private boolean policyTransfer;
        private boolean uiManagement;
        private String adminPassword;
        private boolean superAdmin;
        private boolean createOnly;
        private Set<AdminFeature> features;
        private String dataScope;
    }

    @Value
    public static class FeatureOption {
        AdminFeature key;
        String module;
        String label;
        AdminFeature[] requires;
    }
}
