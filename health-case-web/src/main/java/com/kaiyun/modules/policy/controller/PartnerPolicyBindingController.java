package com.kaiyun.modules.policy.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.pagination.AdminPageQuery;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.policy.service.PartnerPolicyService;
import com.kaiyun.modules.policy.service.PartnerPolicyService.BindingInput;
import com.kaiyun.modules.policy.service.PartnerPolicyService.PendingBinding;
import com.kaiyun.modules.policy.service.PartnerPolicyService.ReceivedPolicy;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_PARTNER_BIND;

@RestController
@RequestMapping("/api/policy/partner-bindings")
public class PartnerPolicyBindingController {
    private final PartnerPolicyService policies;

    public PartnerPolicyBindingController(PartnerPolicyService policies) {
        this.policies = policies;
    }

    /** 分页查询尚未绑定内部账号的合作方用户标识，可按合作方名称或标识搜索。 */
    @GetMapping
    @RequiresFeature(POLICY_PARTNER_BIND)
    public Result<AdminListPage<PendingBinding>> pending(AdminPageQuery query, @RequestParam(defaultValue = "") String keyword) {
        return Result.success(policies.pending(query, keyword));
    }

    /** 查询已接收的合作保单和归属进度。 */
    @GetMapping("/received")
    @RequiresFeature(POLICY_PARTNER_BIND)
    public Result<AdminListPage<ReceivedPolicy>> received(AdminPageQuery query,
            @RequestParam(defaultValue = "") String keyword) {
        return Result.success(policies.received(query, keyword));
    }

    /**
     * 将指定合作方的归属标识绑定到已登录过的账号，并记录此次管理操作。
     *
     * @param input 合作方编号、归属标识及待绑定手机号
     * @param request 管理端鉴权及操作审计上下文
     * @return 绑定完成或相同绑定已存在
     */
    @PutMapping
    @Audited(AuditAction.POLICY_PARTNER_BIND)
    @RequiresFeature(POLICY_PARTNER_BIND)
    public Result<Void> bind(@RequestBody BindingInput input, HttpServletRequest request) {
        PlatformOperationLog.result(request, "合作方/" + input.getCompanyId(), null, null);
        policies.bind(input);
        return Result.success();
    }
}
