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

    @PostMapping("/{id}/changes")
    @RequiresFeature(POLICY_MAINTAIN)
    @Audited(AuditAction.POLICY_CHANGE_SUBMIT)
    public Result<Void> submit(@PathVariable("id") long id, @RequestBody Submission input, HttpServletRequest request) {
        String operator = permissions.requireAdmin(request).getPhone();
        PlatformOperationLog.result(request, "保单/" + id, null, null);
        changes.submit(id, input, operator);
        return Result.success();
    }

    @GetMapping("/{id}/change-fields")
    @RequiresFeature(POLICY_MAINTAIN)
    public Result<EditablePolicy> fields(@PathVariable("id") long id) {
        return Result.success(changes.editablePolicy(id));
    }

    @PutMapping("/changes/{id}/decision")
    @RequiresFeature(POLICY_REVIEW)
    @Audited(AuditAction.POLICY_CHANGE_REVIEW)
    public Result<Void> decide(@PathVariable("id") long id, @RequestBody Decision input, HttpServletRequest request) {
        PlatformOperationLog.result(request, "保单变更/" + id, null, null);
        changes.decide(id, input, permissions.requireAdmin(request).getPhone());
        return Result.success();
    }
}
