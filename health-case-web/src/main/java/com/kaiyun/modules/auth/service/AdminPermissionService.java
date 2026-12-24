package com.kaiyun.modules.auth.service;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.validation.MobilePhone;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import static com.kaiyun.modules.auth.service.AdminFeature.CASE_SETTLEMENT_EXPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_SETTLEMENT_RECONCILE;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_EXPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_IMPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_MAINTAIN;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_PARTNER_BIND;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_PARTNER_EXPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_REVIEW;
import static com.kaiyun.modules.auth.service.AdminFeature.UI_ASSETS;
import static com.kaiyun.modules.auth.service.AdminFeature.UI_PAGES;
import static com.kaiyun.modules.auth.service.AdminFeature.UI_PUBLISH;

@Service
public class AdminPermissionService {
    private static final String GRANT_COLUMNS = "phone, super_admin, policy_transfer, ui_management, "
            + "dashboard_access, case_access, policy_access, project_access, platform_access, user_access, feature_permissions, data_scope";
    private static final String REQUEST_ADMIN = AdminPermissionService.class.getName() + ".grant";
    private static final String VERIFIED_ADMIN = AdminPermissionService.class.getName() + ".verified";
    private static final int MIN_ROOT_PASSWORD_LENGTH = 8;
    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_PASSWORD_LENGTH = 128;

    private final LoginService login;
    private final String rootPhone;
    private final JdbcTemplate jdbc;
    private final SecureRandom random = new SecureRandom();

    public AdminPermissionService(LoginService login, JdbcTemplate jdbc,
            @Value("${app.admin.root-phone:}") String rootPhone) {
        this.login = login;
        this.rootPhone = rootPhone.trim();
        if (!this.rootPhone.isEmpty() && !MobilePhone.isValid(this.rootPhone)) {
            throw new IllegalArgumentException("主超级管理员手机号格式不正确");
        }
        this.jdbc = jdbc;
    }

    /** 验证管理员密码并建立会话，保存密码摘要作为会话是否仍有效的标记。 */
    public Grant login(String phone, String password, HttpServletRequest request) {
        login.validatePhone(phone);
        Account account = find(phone);
        int minLength = rootPhone.equals(phone) ? MIN_ROOT_PASSWORD_LENGTH : MIN_PASSWORD_LENGTH;
        if (account == null || !isValidPassword(password, minLength) || !matches(password, account.passwordHash)) {
            throw badCredentials();
        }
        HttpSession session = request.getSession(true);
        request.changeSessionId();
        session.setAttribute(VERIFIED_ADMIN, new AdminSession(phone, account.passwordHash));
        return account.grant;
    }

    /** 从现有会话移除管理员身份，用户端会话身份可独立使用。 */
    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(VERIFIED_ADMIN);
        }
    }

    /**
     * 重新核对会话对应的管理员和密码摘要。仅在本次请求内复用查询结果。
     *
     * @param request 包含管理员会话的当前请求
     * @return 账号当前生效的权限
     * @throws com.kaiyun.common.exception.BusinessException 管理员身份缺失、已撤销或密码已发生变化
     */
    public Grant requireAdmin(HttpServletRequest request) {
        Object cached = request.getAttribute(REQUEST_ADMIN);
        if (cached instanceof Grant) {
            return (Grant) cached;
        }
        HttpSession session = request.getSession(false);
        Object value = session == null ? null : session.getAttribute(VERIFIED_ADMIN);
        if (value instanceof AdminSession) {
            AdminSession admin = (AdminSession) value;
            Account account = find(admin.phone);
            if (account != null && equal(account.passwordHash, admin.marker)) {
                DataScope.bind(request, account.grant.dataScope);
                request.setAttribute(REQUEST_ADMIN, account.grant);
                return account.grant;
            }
        }
        throw new BusinessException(401, "请使用手机号和管理员密码登录管理端");
    }

    /** 校验管理员已启用指定业务模块。 */
    public void requireModule(HttpServletRequest request, String module) {
        if (!requireAdmin(request).modules.allows(module)) {
            throw new BusinessException(403, "当前账号无此模块权限，请联系超级管理员");
        }
    }

    /** 读取管理员当前是否拥有指定功能权限。 */
    public boolean hasFeature(HttpServletRequest request, AdminFeature feature) {
        return requireAdmin(request).features.contains(feature);
    }

    /** 要求管理员同时拥有列出的全部功能权限。 */
    public void requireFeature(HttpServletRequest request, AdminFeature... features) {
        if (!requireAdmin(request).features.containsAll(Arrays.asList(features))) {
            throw featureDenied();
        }
    }

    /** 要求管理员拥有列出的至少一项功能权限，供共用工作台接口使用。 */
    public void requireAnyFeature(HttpServletRequest request, AdminFeature... features) {
        Set<AdminFeature> granted = requireAdmin(request).features;
        if (Arrays.stream(features).noneMatch(granted::contains)) {
            throw featureDenied();
        }
    }

    private static BusinessException featureDenied() {
        return new BusinessException(403, "当前账号无此功能权限，请联系超级管理员");
    }

    /** 供超级管理员查看账号列表，将主超级管理员的固定授权置于首位。 */
    public List<Grant> list(HttpServletRequest request) {
        requireRoot(request);
        DataScope.current().requireAll();
        List<Grant> grants = jdbc.query(
                "SELECT " + GRANT_COLUMNS + " FROM admin_permission WHERE phone <> ? ORDER BY phone",
                (row, index) -> readGrant(row), rootPhone);
        if (!rootPhone.isEmpty()) {
            grants.add(0, rootGrant());
        }
        return grants;
    }

    /** 为旧调用方提供授权入口，由完整授权方法解析默认或已有的细分权限。 */
    @Transactional
    public void grant(HttpServletRequest request, String phone, AdminModules modules, boolean policyTransfer,
            boolean uiManagement,
            String password, boolean superAdmin, boolean createOnly) {
        grant(request, phone, modules, policyTransfer, uiManagement, password, superAdmin, createOnly, null, null);
    }

    /**
     * 创建或更新管理员账号，校验可管理的角色范围，并将模块及前置依赖计入生效权限。
     *
     * @param request 发起操作的超级管理员会话
     * @param phone 目标管理员手机号
     * @param modules 普通管理员的模块开关
     * @param policyTransfer 旧版保单操作授权
     * @param uiManagement 旧版页面管理授权
     * @param password 可选的新密码，创建时必填
     * @param superAdmin 是否授予超级管理员角色
     * @param createOnly 是否拒绝更新已有账号
     * @param dataScope 公司和项目范围，未传时沿用原授权
     * @param requested 明确提交的功能开关，可为空以保留或推导默认权限
     */
    @Transactional
    public void grant(HttpServletRequest request, String phone, AdminModules modules, boolean policyTransfer,
            boolean uiManagement,
            String password, boolean superAdmin, boolean createOnly, Set<AdminFeature> requested, String dataScope) {
        Grant operator = requireRoot(request);
        DataScope.current().requireAll();
        validateTarget(phone);
        Account existing = find(phone, true);
        if (dataScope == null) dataScope = existing == null ? "" : existing.grant.dataScope;
        DataScope.validate(dataScope, jdbc);
        if (existing != null && createOnly) {
            throw new BusinessException(409, "该手机号已有管理员账号，请通过列表编辑");
        }
        if (existing != null) {
            requireRoleManagement(operator, superAdmin || existing.grant.superAdmin);
        }
        if (superAdmin) {
            modules = AdminModules.ALL;
            policyTransfer = true;
            uiManagement = true;
        } else if (modules == null) {
            throw new BusinessException(400, "请提交模块权限设置");
        }
        policyTransfer = modules.isPolicy() && policyTransfer;
        uiManagement = modules.isPlatform() && uiManagement;
        Set<AdminFeature> features;
        if (superAdmin) {
            features = EnumSet.allOf(AdminFeature.class);
        } else if (requested != null) {
            features = effectiveFeatures(modules, requested);
        } else if (existing != null && existing.featureSettings != null && !existing.grant.superAdmin) {
            features = effectiveFeatures(modules, existing.grant.features);
        } else {
            features = legacyFeatures(modules, policyTransfer, uiManagement);
        }
        policyTransfer = canTransfer(features);
        uiManagement = canManageUi(features);
        String storedFeatures = requested == null && (existing == null || existing.featureSettings == null)
                ? null
                : features.stream().map(AdminFeature::name).collect(Collectors.joining(","));
        String passwordHash;
        if (password == null || password.isEmpty()) {
            if (existing == null) {
                throw new BusinessException(400, "新增管理员须设置专用密码");
            }
            passwordHash = existing.passwordHash;
        } else {
            validatePassword(password);
            Account root = find(rootPhone);
            if (root != null && matches(password, root.passwordHash)) {
                throw new BusinessException(400, "请为该账号设置独立的管理员密码");
            }
            passwordHash = encode(password);
        }
        if (existing == null) {
            try {
                jdbc.update("INSERT INTO admin_permission (" + GRANT_COLUMNS + ", password_hash) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        phone, superAdmin, policyTransfer, uiManagement, modules.isDashboard(), modules.isCases(),
                        modules.isPolicy(), modules.isProject(), modules.isPlatform(), modules.isUsers(),
                        storedFeatures, dataScope, passwordHash);
            } catch (DuplicateKeyException error) {
                throw new BusinessException(409, "该手机号已有管理员账号，请刷新后编辑");
            }
        } else {
            jdbc.update(
                    "UPDATE admin_permission SET super_admin = ?, policy_transfer = ?, ui_management = ?, dashboard_access = ?, "
                            + "case_access = ?, policy_access = ?, project_access = ?, platform_access = ?, user_access = ?, "
                            + "feature_permissions = ?, data_scope = ?, password_hash = ? WHERE phone = ?",
                    superAdmin, policyTransfer, uiManagement, modules.isDashboard(), modules.isCases(),
                    modules.isPolicy(), modules.isProject(), modules.isPlatform(), modules.isUsers(), storedFeatures, dataScope,
                    passwordHash, phone);
        }
    }

    /** 仅为新数据库创建初始账号。已有密码由数据库记录决定。 */
    public void initializeRoot(String password) {
        if (password.isEmpty()) {
            return;
        }
        if (rootPhone.isEmpty()) {
            throw new IllegalStateException("请配置主超级管理员手机号 ADMIN_ROOT_PHONE");
        }
        if (find(rootPhone) != null) {
            return;
        }
        if (!isValidPassword(password, MIN_ROOT_PASSWORD_LENGTH)) {
            throw new IllegalStateException("超级管理员初始密码须为 8 至 128 个字符");
        }
        jdbc.update("INSERT INTO admin_permission (phone, policy_transfer, ui_management, password_hash) "
                + "VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE phone = VALUES(phone)",
                rootPhone, true, true, encode(password));
    }

    /** 核对当前超级管理员密码后进行条件更新，检测并发修改并结束原会话。 */
    public void changeSuperAdminPassword(HttpServletRequest request, String currentPassword, String newPassword) {
        Grant admin = requireRoot(request);
        int minLength = admin.primaryAdmin ? MIN_ROOT_PASSWORD_LENGTH : MIN_PASSWORD_LENGTH;
        if (!isValidPassword(newPassword, minLength)) {
            throw new BusinessException(400, "新密码须为 " + minLength + " 至 128 个字符");
        }
        Account account = find(admin.phone);
        if (account == null || !isValidPassword(currentPassword, minLength)
                || !matches(currentPassword, account.passwordHash)) {
            throw new BusinessException(403, "当前密码不正确");
        }
        if (jdbc.update("UPDATE admin_permission SET password_hash = ? WHERE phone = ? AND password_hash = ?"
                + (admin.primaryAdmin ? "" : " AND super_admin = TRUE"),
                encode(newPassword), admin.phone, account.passwordHash) != 1) {
            throw new BusinessException(409, "密码已发生变化，请重新登录");
        }
        logout(request);
    }

    /** 锁定并删除可管理的目标账号，主超级管理员及受保护角色按授权规则校验。 */
    @Transactional
    public void revoke(HttpServletRequest request, String phone) {
        Grant operator = requireRoot(request);
        DataScope.current().requireAll();
        validateTarget(phone);
        Account existing = find(phone, true);
        requireRoleManagement(operator, existing != null && existing.grant.superAdmin);
        jdbc.update("DELETE FROM admin_permission WHERE phone = ?", phone);
    }

    /** 校验当前账号拥有超级管理员授权。 */
    private Grant requireRoot(HttpServletRequest request) {
        Grant admin = requireAdmin(request);
        if (!admin.superAdmin) {
            throw new BusinessException(403, "只有超级管理员可以管理权限");
        }
        return admin;
    }

    /** 校验当前操作人是否可以调整或撤销现有超级管理员。 */
    private static void requireRoleManagement(Grant operator, boolean managesSuperAdmin) {
        if (managesSuperAdmin && !operator.primaryAdmin) {
            throw new BusinessException(403, "只有主超级管理员可以调整现有账号的超级管理员角色或撤销超级管理员");
        }
    }

    /** 检查目标手机号，保护固定的主超级管理员账号。 */
    private void validateTarget(String phone) {
        login.validatePhone(phone);
        if (rootPhone.equals(phone)) {
            throw new BusinessException(400, "超级管理员的权限固定");
        }
    }

    private Account find(String phone) {
        return find(phone, false);
    }

    /** 按手机号读取账号摘要和生效授权，写入流程可请求行锁。 */
    private Account find(String phone, boolean lock) {
        return jdbc.query("SELECT " + GRANT_COLUMNS + ", password_hash FROM admin_permission WHERE phone = ?"
                + (lock ? " FOR UPDATE" : ""),
                row -> row.next() ? new Account(readGrant(row), row.getString("password_hash"),
                        row.getString("feature_permissions")) : null,
                phone);
    }

    /** 从权限表恢复有效授权，兼容未写入细分权限字段的历史管理员。 */
    private Grant readGrant(ResultSet row) throws SQLException {
        String phone = row.getString("phone");
        if (rootPhone.equals(phone)) {
            return rootGrant();
        }
        if (row.getBoolean("super_admin")) {
            return privilegedGrant(phone, false, row.getString("data_scope"));
        }
        boolean transfer = row.getBoolean("policy_transfer");
        boolean ui = row.getBoolean("ui_management");
        // 未配置模块的旧账号沿用已有专项授权，其余模块由超级管理员显式开启。
        AdminModules modules = new AdminModules(
                allowed(row, "dashboard_access", false), allowed(row, "case_access", false),
                allowed(row, "policy_access", transfer), allowed(row, "project_access", false),
                allowed(row, "platform_access", ui), allowed(row, "user_access", false));
        String stored = row.getString("feature_permissions");
        if (stored == null) {
            Set<AdminFeature> features = legacyFeatures(modules, transfer, ui);
            return new Grant(phone, false, false, canTransfer(features), canManageUi(features), modules, features, row.getString("data_scope"));
        }
        List<String> names = Arrays.asList(stored.split(","));
        Set<AdminFeature> features = effectiveFeatures(modules, Arrays.stream(AdminFeature.values())
                .filter(feature -> names.contains(feature.name())).collect(Collectors.toSet()));
        return new Grant(phone, false, false, canTransfer(features), canManageUi(features), modules, features, row.getString("data_scope"));
    }

    /** 由当前功能权限推导旧版保单操作开关。 */
    private static boolean canTransfer(Set<AdminFeature> features) {
        return features.contains(POLICY_MAINTAIN) || features.contains(POLICY_IMPORT)
                || features.contains(POLICY_EXPORT);
    }

    /** 由当前功能权限推导旧版页面管理开关。 */
    private static boolean canManageUi(Set<AdminFeature> features) {
        return features.contains(UI_PAGES) || features.contains(UI_ASSETS);
    }

    /** 将旧版模块和专项开关换算为细分权限，保留需要显式授权的新能力。 */
    private static Set<AdminFeature> legacyFeatures(AdminModules modules, boolean transfer, boolean ui) {
        Set<AdminFeature> features = EnumSet.allOf(AdminFeature.class);
        features.removeAll(EnumSet.of(POLICY_REVIEW, POLICY_PARTNER_BIND, POLICY_PARTNER_EXPORT,
                CASE_SETTLEMENT_EXPORT, CASE_SETTLEMENT_RECONCILE));
        if (!transfer) {
            features.removeAll(EnumSet.of(POLICY_MAINTAIN, POLICY_IMPORT, POLICY_EXPORT));
        }
        if (!ui) {
            features.removeAll(EnumSet.of(UI_PAGES, UI_PUBLISH, UI_ASSETS));
        }
        return effectiveFeatures(modules, features);
    }

    /** 按目录顺序保留已勾选、所属模块已启用且满足所有前置依赖的功能。 */
    private static Set<AdminFeature> effectiveFeatures(AdminModules modules, Set<AdminFeature> selected) {
        Set<AdminFeature> result = EnumSet.noneOf(AdminFeature.class);
        // Prerequisites occur before dependent capabilities in the catalog.
        for (AdminFeature feature : AdminFeature.values()) {
            if (selected.contains(feature) && modules.allows(feature.getModule())
                    && result.containsAll(Arrays.asList(feature.getRequires()))) {
                result.add(feature);
            }
        }
        return result;
    }

    /** 读取数据库模块开关。旧记录尚未填值时使用兼容默认值。 */
    private static boolean allowed(ResultSet row, String column, boolean fallback) throws SQLException {
        boolean enabled = row.getBoolean(column);
        return row.wasNull() ? fallback : enabled;
    }

    private Grant rootGrant() {
        return privilegedGrant(rootPhone, true, "ALL");
    }

    /** 构造超级管理员的完整授权，并区分主账号和其他超级管理员。 */
    private Grant privilegedGrant(String phone, boolean primary, String scope) {
        return new Grant(phone, true, primary, true, true, AdminModules.ALL, EnumSet.allOf(AdminFeature.class), scope);
    }

    private static BusinessException badCredentials() {
        return new BusinessException(403, "管理员账号或密码不正确");
    }

    /** 按普通新建管理员密码要求进行校验。 */
    private static void validatePassword(String password) {
        if (!isValidPassword(password, MIN_PASSWORD_LENGTH)) {
            throw new BusinessException(400, "管理员密码须为 12 至 128 个字符");
        }
    }

    /** 检查给定角色要求的密码长度，并拒绝全空白值。 */
    private static boolean isValidPassword(String password, int minLength) {
        return password != null && password.length() >= minLength && password.length() <= MAX_PASSWORD_LENGTH
                && !password.trim().isEmpty();
    }

    /** 以字节比较校验密码摘要或会话标记。 */
    private static boolean equal(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    /** 用新的随机盐生成持久化密码摘要。 */
    private String encode(String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return hash(password, salt);
    }

    /** 解码已有摘要中的盐并验证密码，无法解析的历史内容视为验证失败。 */
    private static boolean matches(String password, String encoded) {
        int separator = encoded.indexOf(':');
        if (separator <= 0) {
            return false;
        }
        try {
            byte[] salt = Base64.getDecoder().decode(encoded.substring(0, separator));
            return salt.length == 16 && equal(encoded, hash(password, salt));
        } catch (IllegalArgumentException invalidHash) {
            return false;
        }
    }

    /** 用 PBKDF2 派生密码摘要，返回包含盐的持久化格式。 */
    private static String hash(String password, byte[] salt) {
        PBEKeySpec input = new PBEKeySpec(password.toCharArray(), salt, 600_000, 256);
        try {
            byte[] digest = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(input).getEncoded();
            Base64.Encoder encoder = Base64.getEncoder();
            return encoder.encodeToString(salt) + ":" + encoder.encodeToString(digest);
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("管理员密码验证不可用", error);
        } finally {
            input.clearPassword();
        }
    }

    @lombok.Value
    public static class Grant {
        String phone;
        boolean superAdmin;
        boolean primaryAdmin;
        boolean policyTransfer;
        boolean uiManagement;
        AdminModules modules;
        Set<AdminFeature> features;
        String dataScope;
    }

    @lombok.Value
    private static class AdminSession implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        String phone;
        String marker;
    }

    @lombok.Value
    private static class Account {
        Grant grant;
        String passwordHash;
        String featureSettings;
    }
}
