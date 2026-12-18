package com.kaiyun.infrastructure.logging;

import com.kaiyun.modules.platform.vo.OperationLogVO;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/** 浏览器报告的公网 IP 只作审计参考，不作为身份验证或访问权限的依据。 */
public final class AuditIpContext {
    private static final String REPORTED = AuditIpContext.class.getName() + ".reported";
    private static final String LOGIN_IP = AuditIpContext.class.getName() + ".loginIp";
    private static final String SESSION_SNAPSHOT = AuditIpContext.class.getName() + ".snapshot";
    private AuditIpContext() { }

    /** 解析浏览器上报的公网地址并保存到当前请求，供操作审计参考。 */
    public static void report(HttpServletRequest request, String value) {
        request.setAttribute(REPORTED, PublicIpAddress.parse(value));
    }

    /** 将成功登录时浏览器上报的地址保存至已有会话。 */
    public static void rememberLogin(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.setAttribute(LOGIN_IP, request.getAttribute(REPORTED));
    }

    /** 在执行操作前复制会话中的登录地址，供退出等可能清除会话信息的请求继续记录。 */
    public static void snapshot(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) request.setAttribute(SESSION_SNAPSHOT, session.getAttribute(LOGIN_IP));
    }

    /** 移除当前会话保存的浏览器登录地址。 */
    public static void clearLogin(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.removeAttribute(LOGIN_IP);
    }

    /** 按连接地址、当前浏览器上报及已有登录快照的顺序选择可用的公网地址，并标注来源。 */
    public static void apply(HttpServletRequest request, OperationLogVO entry, boolean login) {
        String direct = PublicIpAddress.parse(request.getRemoteAddr());
        String reported = PublicIpAddress.parse((String) request.getAttribute(REPORTED));
        // 登录失败不能借用旧会话的 IP；后续操作引用登录结果时明确标注来源。
        String priorLogin = login || "-".equals(entry.getOperator()) ? null
                : PublicIpAddress.parse((String) request.getAttribute(SESSION_SNAPSHOT));
        entry.setPublicIp(direct != null ? direct : reported != null ? reported : priorLogin != null ? priorLogin : "");
        entry.setIpSource(direct != null ? "REQUEST" : reported != null ? "BROWSER" : priorLogin != null ? "BROWSER_LOGIN" : "UNAVAILABLE");
    }
}
