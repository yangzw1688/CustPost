package com.kaiyun.modules.policy.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.pagination.AdminPageQuery;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.policy.service.PolicyChangeService.Change;
import com.kaiyun.modules.policy.service.PolicyChangeService.Decision;
import com.kaiyun.modules.policy.service.PolicyChangeService.EditablePolicy;
import com.kaiyun.modules.policy.service.PolicyChangeService.Submission;
import com.kaiyun.modules.policy.service.PolicyChangeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_MAINTAIN;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_REVIEW;

@RestController
@RequestMapping("/api/policy")
public class PolicyChangeController {
    private final PolicyChangeService changes;
    private final AdminPermissionService permissions;

    public PolicyChangeController(PolicyChangeService changes, AdminPermissionService permissions) {
        this.changes = changes;
        this.permissions = permissions;
    }

    /**
     * 分页查询保单变更。审核范围可查全部申请，维护范围仅返回当前管理员提交的申请。
     *
     * @param query 分页参数
     * @param status 可选的申请状态
     * @param scope 审核或本人范围。留空时根据审核权限选择
     * @param request 当前管理员会话
     * @return 相应权限范围内的变更申请页
     */
    @GetMapping("/changes")
    public Result<AdminListPage<Change>> page(AdminPageQuery query,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "scope", defaultValue = "") String scope, HttpServletRequest request) {
        if ("review".equals(scope) || scope.isEmpty() && permissions.hasFeature(request, POLICY_REVIEW)) {
            permissions.requireFeature(request, POLICY_REVIEW);
            return Result.success(changes.page(query, status, null));
        }
        permissions.requireFeature(request, POLICY_MAINTAIN);
        return Result.success(changes.page(query, status, permissions.requireAdmin(request).getPhone()));
    }

    /** 提交保单变更申请。申请先进入待审核状态，审核通过后才写入保单。 */
    @PostMapping("/{id}/changes")
    @RequiresFeature(POLICY_MAINTAIN)
    @Audited(AuditAction.POLICY_CHANGE_SUBMIT)
    public Result<Void> submit(@PathVariable("id") long id, @RequestBody Submission input, HttpServletRequest request) {
        String operator = permissions.requireAdmin(request).getPhone();
        PlatformOperationLog.result(request, "保单/" + id, null, null);
        changes.submit(id, input, operator);
        return Result.success();
    }

    /** 读取允许变更的当前保单字段，作为表单预填和提交时的原始版本校验依据。 */
    @GetMapping("/{id}/change-fields")
    @RequiresFeature(POLICY_MAINTAIN)
    public Result<EditablePolicy> fields(@PathVariable("id") long id) {
        return Result.success(changes.editablePolicy(id));
    }

    /** 审核指定的待处理保单变更，根据决定保存新字段或记录驳回原因。 */
    @PutMapping("/changes/{id}/decision")
    @RequiresFeature(POLICY_REVIEW)
    @Audited(AuditAction.POLICY_CHANGE_REVIEW)
    public Result<Void> decide(@PathVariable("id") long id, @RequestBody Decision input, HttpServletRequest request) {
        PlatformOperationLog.result(request, "保单变更/" + id, null, null);
        changes.decide(id, input, permissions.requireAdmin(request).getPhone());
        return Result.success();
    }
}
