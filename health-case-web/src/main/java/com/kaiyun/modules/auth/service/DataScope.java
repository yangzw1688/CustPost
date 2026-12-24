package com.kaiyun.modules.auth.service;

import com.kaiyun.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import javax.servlet.http.HttpServletRequest;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** 数据范围属于管理员账号，与模块和功能授权取交集。仅由后端已验证的会话绑定。 */
public final class DataScope {
    private static final String KEY = DataScope.class.getName();
    private static final DataScope ALL = new DataScope("ALL");
    private final boolean all;
    private final Set<Long> companies = new TreeSet<>();
    private final Set<Long> projects = new TreeSet<>();

    private DataScope(String value) {
        all = "ALL".equals(value);
        if (all || value == null || value.isEmpty()) return;
        if (value.length() > 12000) throw invalid();
        for (String token : value.split(",", -1)) {
            if (!token.matches("[CP]:[1-9][0-9]{0,18}")) throw invalid();
            try {
                (token.startsWith("C:") ? companies : projects).add(Long.parseLong(token.substring(2)));
            } catch (NumberFormatException error) {
                throw invalid();
            }
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(400, "数据范围无效，请重新选择保险公司或项目");
    }

    /** 范围只接受存在的公司和项目 ID。空范围表示无业务数据权限。 */
    static void validate(String value, JdbcTemplate jdbc) {
        DataScope scope = new DataScope(value);
        if (!scope.all && (jdbc.queryForObject("SELECT COUNT(*) FROM insurance_company WHERE id IN "
                + ids(scope.companies), Integer.class) != scope.companies.size()
                || jdbc.queryForObject("SELECT COUNT(*) FROM service_project WHERE id IN "
                + ids(scope.projects), Integer.class) != scope.projects.size())) throw invalid();
    }

    static void bind(HttpServletRequest request, String value) {
        request.setAttribute(KEY, new DataScope(value));
    }

    /** 用户端按本人归属鉴权，后台任务没有管理员请求，不继承任何管理员的限制。 */
    public static DataScope current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        DataScope scope = attributes == null ? null : (DataScope) attributes.getAttribute(KEY, RequestAttributes.SCOPE_REQUEST);
        return scope == null ? ALL : scope;
    }

    public boolean unrestricted() { return all; }

    public void requireAll() {
        if (!all) throw new BusinessException(403, "此操作需要全部数据范围");
    }

    public boolean coversCompany(Long id) { return all || (id != null && companies.contains(id)); }

    public void requireCompany(Long id) {
        if (!coversCompany(id)) throw new BusinessException(403, "未授权管理该保险公司全部项目");
    }

    // SQL 只拼接内部固定列名和经 Long 解析的正整数，拒绝任何来自请求的 SQL 片段。
    private static String ids(Set<Long> values) {
        return values.isEmpty() ? "(NULL)" : values.stream().map(String::valueOf).collect(Collectors.joining(",", "(", ")"));
    }

    public String companies(String column) {
        return all ? "1=1" : column + " IN " + ids(companies);
    }

    public String visibleCompanies(String column) {
        return all ? "1=1" : "(" + companies(column) + " OR " + column
                + " IN (SELECT insurer_id FROM service_project WHERE id IN " + ids(projects) + "))";
    }

    public String projects(String column) {
        return all ? "1=1" : column + " IN (SELECT ds.id FROM service_project ds WHERE "
                + companies("ds.insurer_id") + " OR ds.id IN " + ids(projects) + ")";
    }

    public String policies(String column) {
        return all ? "1=1" : column + " IN (SELECT dp.id FROM service_policy dp WHERE " + projects("dp.project_id") + ")";
    }

    public String cases(String column) {
        return all ? "1=1" : column + " IN (SELECT dr.id FROM service_record dr WHERE " + policies("dr.policy_id") + ")";
    }

    /** MyBatis 动态语句只调用固定入口，不从查询 DTO 读取授权条件。 */
    public static String caseFilter() { return current().policies("sr.policy_id"); }
    public static String recordFilter() { return current().policies("r.policy_id"); }
    public static String policyFilter() { return current().projects("p.project_id"); }
}
