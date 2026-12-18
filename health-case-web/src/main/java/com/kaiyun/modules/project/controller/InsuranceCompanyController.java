package com.kaiyun.modules.project.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.project.dto.ManagementInputs.CompanyInput;
import com.kaiyun.modules.project.dto.ManagementInputs.ConnectionInput;
import com.kaiyun.modules.project.dto.ManagementQuery;
import com.kaiyun.modules.project.service.InsuranceCompanyService;
import com.kaiyun.modules.project.vo.ManagementViews.Company;
import com.kaiyun.modules.project.vo.ManagementViews.CompanyDetails;
import com.kaiyun.modules.project.vo.ManagementViews.Connection;
import com.kaiyun.modules.project.vo.ManagementViews.PushRecord;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.INSURER_CONNECTION;
import static com.kaiyun.modules.auth.service.AdminFeature.INSURER_EDIT;
import static com.kaiyun.modules.auth.service.AdminFeature.INSURER_PUSH_HISTORY;
import static com.kaiyun.modules.auth.service.AdminFeature.INSURER_VIEW;
import static com.kaiyun.modules.auth.service.AdminFeature.PROJECT_VIEW;
import static com.kaiyun.modules.auth.service.AdminModules.CASES;
import static com.kaiyun.modules.auth.service.AdminModules.PROJECT;

@RestController
@RequestMapping("/api/insurers")
public class InsuranceCompanyController {
    private final InsuranceCompanyService service;
    private final AdminPermissionService permissions;

    public InsuranceCompanyController(InsuranceCompanyService service, AdminPermissionService permissions) {
        this.service = service;
        this.permissions = permissions;
    }

    /** 按管理端筛选条件分页查询保险公司及当前生效环境。 */
    @RequiresFeature(INSURER_VIEW)
    @GetMapping
    public Result<AdminListPage<Company>> page(ManagementQuery query, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        return Result.success(service.page(query));
    }

    /** 读取指定保险公司的基本资料及业务汇总。 */
    @RequiresFeature(INSURER_VIEW)
    @GetMapping("/{id}")
    public Result<Company> detail(@PathVariable long id, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        return Result.success(service.detail(id));
    }

    /** 读取公司详情。有对接配置权限时附带分环境配置摘要。 */
    @GetMapping("/{id}/details")
    @RequiresFeature(INSURER_VIEW)
    public Result<CompanyDetails> details(@PathVariable long id, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        return Result.success(permissions.hasFeature(request, INSURER_CONNECTION) ? service.details(id)
                : new CompanyDetails(service.detail(id), Collections.emptyList()));
    }

    /** 提供项目表单的保险公司选项。已选公司不在当前筛选页时补回该选项。 */
    @GetMapping("/options")
    @RequiresFeature(PROJECT_VIEW)
    public Result<List<CompanyOption>> options(ManagementQuery query,
            @RequestParam(name = "selected", required = false) Long selected) {
        List<CompanyOption> options = service.page(query).getRows().stream()
                .map(company -> new CompanyOption(company.getId(), company.getCode(), company.getName()))
                .collect(Collectors.toCollection(ArrayList::new));
        if (selected != null && options.stream().noneMatch(option -> selected.equals(option.getId()))) {
            Company company = service.detail(selected);
            options.add(0, new CompanyOption(company.getId(), company.getCode(), company.getName()));
        }
        return Result.success(options);
    }

    /** 新增保险公司资料并记录操作。生效环境受对接配置权限控制。 */
    @PostMapping
    @Audited(AuditAction.INSURER_SAVE)
    @RequiresFeature(INSURER_EDIT)
    public Result<Company> create(@RequestBody CompanyInput input, HttpServletRequest request) {
        return save(null, input, request);
    }

    /** 按版本号更新公司资料，避免覆盖其他管理员的修改。 */
    @PutMapping("/{id}")
    @Audited(AuditAction.INSURER_SAVE)
    @RequiresFeature(INSURER_EDIT)
    public Result<Company> update(@PathVariable long id, @RequestBody CompanyInput input, HttpServletRequest request) {
        return save(id, input, request);
    }

    /** 统一保存公司资料。缺少对接配置权限时沿用已有环境，新公司使用测试环境。 */
    private Result<Company> save(Long id, CompanyInput input, HttpServletRequest request) {
        if (!permissions.hasFeature(request, INSURER_CONNECTION)) {
            input.setActiveEnvironment(id == null ? "TEST" : service.detail(id).getActiveEnvironment());
        }
        Company value = service.save(id, input);
        PlatformOperationLog.result(request, "保险公司/" + value.getId() + "/资料", value.getVersion(), null);
        PlatformOperationLog.details(request, "启用=" + value.isEnabled() + "；生效环境=" + value.getActiveEnvironment());
        return Result.success(value);
    }

    @lombok.Value
    public static class CompanyOption {
        Long id;
        String code;
        String name;
    }

    /** 读取指定保险公司各环境的对接配置摘要，令牌字段只显示配置状态。 */
    @RequiresFeature(INSURER_CONNECTION)
    @GetMapping("/{id}/connections")
    public Result<List<Connection>> connections(@PathVariable long id, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        return Result.success(service.connections(id));
    }

    /** 保存指定环境的接收地址、状态和鉴权配置，记录此次操作。 */
    @PutMapping("/{id}/connections/{environment}")
    @Audited(AuditAction.INSURER_CONNECTION)
    @RequiresFeature(INSURER_CONNECTION)
    public Result<Connection> connection(@PathVariable long id, @PathVariable String environment,
            @RequestBody ConnectionInput input, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        Connection value = service.saveConnection(id, environment, input);
        PlatformOperationLog.result(request, "保险公司/" + id + "/" + environment, value.getVersion(), null);
        PlatformOperationLog.details(request,
                "对接状态=" + value.getStatus() + "；鉴权方式=" + value.getAuthType() + "；已配置令牌=" + value.isTokenConfigured());
        return Result.success(value);
    }

    /** 按保险公司当前项目归属，分页查询对应案件的推送任务。 */
    @RequiresFeature(INSURER_PUSH_HISTORY)
    @GetMapping("/{id}/push-records")
    public Result<AdminListPage<PushRecord>> pushes(@PathVariable long id, ManagementQuery query,
            HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        permissions.requireModule(request, CASES);
        return Result.success(service.pushRecords(id, query));
    }
}
