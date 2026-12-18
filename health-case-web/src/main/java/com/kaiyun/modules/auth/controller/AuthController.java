package com.kaiyun.modules.auth.controller;

import com.kaiyun.common.web.Result;
import com.kaiyun.modules.auth.service.LoginService;
import org.springframework.web.bind.annotation.*;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final LoginService loginService;
    public AuthController(LoginService loginService) {
        this.loginService = loginService;
    }

    public static class LoginRequest {
        private String phone;
        private String code;
        public String getPhone() { return phone; }
        public void setPhone(String phone) { this.phone = phone; }
        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
    }

    /** 为指定手机号发起登录验证码请求。真实短信模式返回发送冷却时间，测试模式返回已配置的测试提示。 */
    @PostMapping("/send-code")
    public Result<Map<String, Object>> sendCode(@RequestBody LoginRequest input,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Result.success(loginService.sendCode(input.getPhone(), request.getRemoteAddr()));
    }

    /** 校验手机号及验证码，记录成功登录并轮换会话标识。成功响应返回本次用户会话的手机号。 */
    @PostMapping("/login")
    public Result<Map<String, String>> login(@RequestBody LoginRequest input,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        loginService.validateCredentials(input.getPhone(), input.getCode());
        loginService.login(input.getPhone(), request);
        return Result.success(loginService.currentUser(request));
    }

    /** 返回当前用户端会话里的身份信息，供页面恢复登录状态。 */
    @GetMapping("/me")
    public Result<Map<String, String>> me(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Result.success(loginService.currentUser(request));
    }

    /** 清除用户端登录身份。重复调用仍可返回成功。 */
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        loginService.logout(request);
        return Result.success();
    }
}
