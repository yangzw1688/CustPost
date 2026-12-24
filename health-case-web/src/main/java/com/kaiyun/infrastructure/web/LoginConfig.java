package com.kaiyun.infrastructure.web;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.LoginService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.cases.mapper.ServiceRecordImageMapper;
import com.kaiyun.modules.policy.controller.PartnerPolicyInboundController;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import org.springframework.web.util.UrlPathHelper;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import static com.kaiyun.modules.auth.service.AdminFeature.CASE_IMAGES;
import static com.kaiyun.modules.auth.service.AdminModules.CASES;
import static com.kaiyun.modules.auth.service.AdminModules.POLICY;

/** 页面资源公开加载，用户与管理员接口分别校验登录身份。 */
@Configuration
public class LoginConfig implements WebMvcConfigurer {
    private static final String SUPPLEMENT_PATH = "/api/service-record/{id:[0-9]+}/supplement";
    private final UrlPathHelper paths = new UrlPathHelper();
    private final LoginService loginService;
    private final AdminPermissionService admins;
    private final ServiceRecordImageMapper images;
    private final PlatformOperationLog operations;

    public LoginConfig(LoginService loginService, AdminPermissionService admins, ServiceRecordImageMapper images,
            PlatformOperationLog operations) {
        this.loginService = loginService;
        this.admins = admins;
        this.images = images;
        this.operations = operations;
    }

    /** 构造用户端、管理端或共用路径的会话拦截器，并对历史附件追加归属校验。 */
    private HandlerInterceptor interceptor(boolean adminOnly, boolean shared) {
        return new HandlerInterceptor() {
            /** 校验当前路径适用的会话身份，失败时按 API 或静态资源处理方式返回状态。 */
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if ("OPTIONS".equals(request.getMethod())) {
                    return true;
                }
                response.setHeader("Cache-Control", "no-store");
                try {
                    if (adminOnly || (shared && loginService.userPhone(request) == null)) {
                        PlatformOperationLog.operator(request, admins.requireAdmin(request).getPhone());
                    } else {
                        loginService.currentUser(request);
                    }
                    if (handler instanceof ResourceHttpRequestHandler) {
                        requireAttachmentAccess(request);
                    }
                } catch (BusinessException exception) {
                    // 历史附件由静态资源处理器提供，需在此返回未登录状态。
                    if (!(handler instanceof ResourceHttpRequestHandler)) {
                        throw exception;
                    }
                    response.setStatus(exception.getStatus());
                    return false;
                }
                return true;
            }
        };
    }

    /** 允许附件所属用户读取历史本地文件，其他访问按管理端理赔影像权限校验。 */
    private void requireAttachmentAccess(HttpServletRequest request) {
        String path = paths.getPathWithinApplication(request);
        if (!path.startsWith("/upload/case/")) {
            return;
        }
        String phone = loginService.userPhone(request);
        if (phone == null || !images.findOwnedUrls(phone, path).contains(path)) {
            admins.requireFeature(request, CASE_IMAGES);
            if (!images.findVisibleUrls(path).contains(path)) throw new BusinessException(404, "附件不存在");
        }
    }

    /** 按请求路径注册审计、会话、模块及方法权限校验，使拒绝请求也能留下审计结果。 */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 在鉴权前进入，确保被拒绝的审计操作同样记录；普通读取接口无审计注解。
        registry.addInterceptor(operations).addPathPatterns("/api/**");
        registry.addInterceptor(interceptor(false, false))
                .addPathPatterns("/api/auth/me", "/api/policy/mine", "/api/service-record/list",
                        "/api/service-record/save", SUPPLEMENT_PATH);
        registry.addInterceptor(interceptor(false, true))
                .addPathPatterns("/api/service-record/{id:[0-9]+}", "/api/ui", "/api/ui/pages/{slug}/content",
                        "/upload/case/**");
        registry.addInterceptor(interceptor(true, false)).addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/**", "/api/admin/auth/**", "/api/policy/mine",
                        "/api/service-record/list",
                        "/api/service-record/save", SUPPLEMENT_PATH, "/api/service-record/{id:[0-9]+}", "/api/ui",
                        "/api/messaging/case-push/receive", "/api/ui/pages/{slug}/content", PartnerPolicyInboundController.PATH);
        registry.addInterceptor(moduleInterceptor(CASES)).addPathPatterns("/api/service-record/**")
                .excludePathPatterns("/api/service-record/list", "/api/service-record/save", SUPPLEMENT_PATH,
                        "/api/service-record/{id:[0-9]+}");
        registry.addInterceptor(moduleInterceptor(POLICY)).addPathPatterns("/api/policy/**")
                .excludePathPatterns("/api/policy/mine");
        registry.addInterceptor(new HandlerInterceptor() {
            /** 为声明了功能权限的处理方法执行细分授权校验。 */
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!"OPTIONS".equals(request.getMethod()) && handler instanceof HandlerMethod) {
                    RequiresFeature rule = ((HandlerMethod) handler).getMethodAnnotation(RequiresFeature.class);
                    if (rule != null) {
                        admins.requireFeature(request, rule.value());
                    }
                }
                return true;
            }
        }).addPathPatterns("/api/**");
    }

    /** 为指定模块增加访问校验，跳过浏览器的预检请求。 */
    private HandlerInterceptor moduleInterceptor(String module) {
        return new HandlerInterceptor() {
            /** 在执行接口前确认所属模块已授权，预检请求直接通过。 */
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!"OPTIONS".equals(request.getMethod())) {
                    admins.requireModule(request, module);
                }
                return true;
            }
        };
    }
}
