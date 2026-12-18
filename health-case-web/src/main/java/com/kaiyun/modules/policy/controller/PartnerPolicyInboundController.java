package com.kaiyun.modules.policy.controller;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.web.Result;
import com.kaiyun.modules.policy.service.PartnerPolicyService;
import com.kaiyun.modules.policy.service.PartnerPolicyService.IncomingPolicy;
import com.kaiyun.modules.policy.service.PartnerPolicyService.Receipt;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;

@RestController
public class PartnerPolicyInboundController {
    public static final String PATH = "/api/integrations/policies";
    private final PartnerPolicyService policies;
    private final Map<String, String> tokens;

    public PartnerPolicyInboundController(PartnerPolicyService policies, Environment environment) {
        this.policies = policies;
        this.tokens = Binder.get(environment).bind("app.partner-inbound.tokens", Bindable.mapOf(String.class, String.class))
                .orElse(Collections.emptyMap());
    }

    /**
     * 接收一份合作保单。以合作方独立令牌鉴权，校验项目归属，并返回接收及绑定状态。
     *
     * @param partner 请求头携带的合作方编码
     * @param authorization 合作方配置的入站 Bearer 令牌
     * @param input 保单业务字段及至少一个外部用户归属标识
     * @return 包含重传状态和是否已有归属绑定的接收回执
     */
    @PostMapping(value = PATH, consumes = MediaType.APPLICATION_JSON_VALUE)
    public Result<Receipt> receive(@RequestHeader(value = "X-Partner-Code", required = false) String partner,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody IncomingPolicy input) {
        String code = partner == null ? "" : partner.toLowerCase(Locale.ROOT);
        String token = tokens.get(code);
        if (!code.matches("[a-z][a-z0-9_-]{0,39}") || token == null || token.trim().isEmpty() || authorization == null
                || !MessageDigest.isEqual(("Bearer " + token).getBytes(StandardCharsets.UTF_8), authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException(401, "合作方身份验证失败");
        }
        return Result.success(policies.receive(code, input));
    }
}
