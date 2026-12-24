package com.kaiyun.modules.policy.service;

import com.kaiyun.modules.auth.service.DataScope;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.pagination.AdminPageQuery;
import com.kaiyun.modules.auth.service.LoginService;
import com.kaiyun.modules.policy.entity.ServicePolicy;
import com.kaiyun.modules.policy.entity.ServicePolicyOperationLog;
import com.kaiyun.modules.policy.mapper.ServicePolicyMapper;
import com.kaiyun.modules.policy.mapper.ServicePolicyOperationLogMapper;
import com.kaiyun.modules.project.service.ProjectService;
import lombok.Data;
import lombok.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class PartnerPolicyService {
    private static final String PENDING = " FROM ("
            + "SELECT company_id, applicant_reference AS customer_reference FROM partner_policy_source WHERE applicant_reference IS NOT NULL"
            + " UNION SELECT company_id, insured_reference AS customer_reference FROM partner_policy_source WHERE insured_reference IS NOT NULL"
            + ") refs JOIN insurance_company c ON c.id=refs.company_id LEFT JOIN partner_customer_binding b"
            + " ON b.company_id=refs.company_id AND b.customer_reference=refs.customer_reference"
            + " WHERE b.company_id IS NULL AND (LOCATE(LOWER(?), LOWER(c.name))>0 OR LOCATE(LOWER(?), refs.customer_reference)>0)";
    private static final String RECEIVED_FROM = " FROM partner_policy_source src"
            + " JOIN insurance_company c ON c.id=src.company_id JOIN service_policy p ON p.id=src.policy_id"
            + " LEFT JOIN service_project pr ON pr.id=p.project_id";
    private static final String RECEIVED_FILTER =
            " WHERE (LOCATE(LOWER(?),LOWER(c.name))>0 OR LOCATE(LOWER(?),LOWER(src.external_policy_id))>0"
            + " OR LOCATE(LOWER(?),LOWER(p.policy_no))>0)";

    private final JdbcTemplate jdbc;
    private final ServicePolicyMapper policies;
    private final ServicePolicyOperationLogMapper logs;
    private final ProjectService projects;
    private final LoginService login;

    public PartnerPolicyService(JdbcTemplate jdbc, ServicePolicyMapper policies, ServicePolicyOperationLogMapper logs,
            ProjectService projects, LoginService login) {
        this.jdbc = jdbc;
        this.policies = policies;
        this.logs = logs;
        this.projects = projects;
        this.login = login;
    }

    /**
     * 校验合作方及项目范围，按合作方和外部保单编号幂等入库，并复用已有账号绑定。
     *
     * @param partnerCode 已通过入站鉴权的合作方编码
     * @param input 保单字段及外部归属标识
     * @return 包含是否重传和是否至少有一个已绑定账号的回执
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Receipt receive(String partnerCode, IncomingPolicy input) {
        String externalId = reference(input.getExternalPolicyId());
        String projectCode = reference(input.getProjectCode());
        String applicant = optionalReference(input.getApplicantReference());
        String insured = optionalReference(input.getInsuredReference());
        String policyNo = text(input.getPolicyNo(), 64, "保单号");
        String product = text(input.getProductName(), 200, "产品名称");
        String status = text(input.getStatus(), 30, "保单状态").toUpperCase(Locale.ROOT);
        if (!Arrays.asList("ACTIVE", "PENDING", "EXPIRED", "CANCELLED").contains(status)) {
            throw new BusinessException(400, "保单状态不正确");
        }
        if (applicant == null && insured == null) {
            throw new BusinessException(400, "至少提供一个投保人或被保人归属标识");
        }
        LocalDate start = input.getStartDate();
        LocalDate end = input.getEndDate();
        if (PolicyDates.isInvalidPeriod(start, end)) {
            throw new BusinessException(400, "保障日期不正确");
        }
        String fingerprint = fingerprint(projectCode, policyNo, product, status, applicant, insured, start, end);

        // 同一合作方的入站和绑定共用行锁，避免并发时漏掉保单归属。
        List<Long> companies = jdbc.queryForList("SELECT id FROM insurance_company WHERE LOWER(code)=?", Long.class, partnerCode);
        if (companies.size() != 1 || jdbc.queryForList("SELECT id FROM insurance_company WHERE id=? AND enabled=TRUE FOR UPDATE",
                Long.class, companies.get(0)).isEmpty()) {
            throw new BusinessException(403, "合作方不存在、已停用或编码不唯一");
        }
        long companyId = companies.get(0);
        List<String> previous = jdbc.queryForList("SELECT request_fingerprint FROM partner_policy_source WHERE company_id=? AND external_policy_id=? FOR UPDATE",
                String.class, companyId, externalId);
        if (!previous.isEmpty()) {
            if (!fingerprint.equals(previous.get(0))) throw new BusinessException(409, "该合作保单已接收，提交内容不一致");
            return new Receipt(externalId, true, boundPhone(companyId, applicant) != null || boundPhone(companyId, insured) != null);
        }

        List<Long> projectIds = jdbc.queryForList("SELECT id FROM service_project WHERE insurer_id=? AND LOWER(code)=? FOR UPDATE",
                Long.class, companyId, projectCode);
        if (projectIds.size() != 1) throw new BusinessException(403, "当前合作方的项目编号无效");
        long projectId = projectIds.get(0);
        projects.requireActive(projectId);
        if (!policies.selectExistingPolicyNumbers(Collections.singletonList(policyNo)).isEmpty()) {
            throw new BusinessException(409, "保单号已存在");
        }

        String applicantPhone = boundPhone(companyId, applicant);
        String insuredPhone = Objects.equals(applicant, insured) ? applicantPhone : boundPhone(companyId, insured);
        LocalDateTime now = LocalDateTime.now();
        ServicePolicy policy = new ServicePolicy();
        policy.setProjectId(projectId);
        policy.setPolicyNo(policyNo);
        policy.setProductName(product);
        policy.setStatus(status);
        policy.setStartDate(start);
        policy.setEndDate(end);
        policy.setApplicantPhone(applicantPhone);
        policy.setInsuredPhone(insuredPhone);
        policy.setCreateTime(now);
        policy.setUpdateTime(now);
        try {
            if (policies.insert(policy) != 1 || policy.getId() == null) throw new IllegalStateException("合作保单未能保存");
        } catch (DuplicateKeyException error) {
            throw new BusinessException(409, "保单号已存在");
        }
        jdbc.update("INSERT INTO partner_policy_source (company_id,external_policy_id,policy_id,applicant_reference,insured_reference,request_fingerprint)"
                + " VALUES (?,?,?,?,?,?)", companyId, externalId, policy.getId(), applicant, insured, fingerprint);

        ServicePolicyOperationLog log = new ServicePolicyOperationLog();
        log.setPolicyId(policy.getId());
        log.setOperationType("CREATE");
        log.setOperationContent("接收合作方保单");
        log.setOperator("企业对接");
        log.setCreateTime(now);
        if (logs.insert(log) != 1) throw new IllegalStateException("合作保单操作记录未能保存");
        return new Receipt(externalId, false, applicantPhone != null || insuredPhone != null);
    }

    /** 按合作方或归属标识查询待绑定列表。同一合作方重复使用的标识只列出一次。 */
    @Transactional(readOnly = true)
    public AdminListPage<PendingBinding> pending(AdminPageQuery query, String keyword) {
        String search = keyword.trim();
        if (search.length() > 80) throw new BusinessException(400, "搜索内容过长");
        long total = jdbc.queryForObject("SELECT COUNT(*)" + PENDING + " AND " + DataScope.current().companies("c.id"), Long.class, search, search);
        int page = query.pageWithin(total);
        List<PendingBinding> rows = jdbc.query("SELECT refs.company_id,c.name,refs.customer_reference" + PENDING + " AND " + DataScope.current().companies("c.id")
                        + " ORDER BY c.name, refs.company_id, refs.customer_reference LIMIT ? OFFSET ?",
                (row, index) -> new PendingBinding(row.getLong(1), row.getString(2), row.getString(3)),
                search, search, query.getSize(), query.offset(page));
        return new AdminListPage<>(page, total, rows);
    }

    /** 分页查询已接收的合作保单及归属进度，响应不读取内部账号的身份字段。 */
    public AdminListPage<ReceivedPolicy> received(AdminPageQuery query, String keyword) {
        String search = keyword.trim();
        if (search.length() > 80) throw new BusinessException(400, "搜索内容过长");
        long total = jdbc.queryForObject("SELECT COUNT(*)" + RECEIVED_FROM + RECEIVED_FILTER + " AND " + DataScope.policyFilter(), Long.class, search, search, search);
        int page = query.pageWithin(total);
        List<ReceivedPolicy> rows = jdbc.query("SELECT c.name,src.external_policy_id,p.policy_no,p.product_name,pr.name,"
                        + "p.status,src.received_at, CASE WHEN src.applicant_reference IS NULL AND src.insured_reference IS NULL"
                        + " THEN 'NONE' WHEN (src.applicant_reference IS NULL OR applicant.company_id IS NOT NULL)"
                        + " AND (src.insured_reference IS NULL OR insured.company_id IS NOT NULL) THEN 'BOUND'"
                        + " WHEN applicant.company_id IS NOT NULL OR insured.company_id IS NOT NULL THEN 'PARTIAL'"
                        + " ELSE 'PENDING' END AS binding_status"
                        + RECEIVED_FROM + " LEFT JOIN partner_customer_binding applicant ON applicant.company_id=src.company_id"
                        + " AND applicant.customer_reference=src.applicant_reference"
                        + " LEFT JOIN partner_customer_binding insured ON insured.company_id=src.company_id"
                        + " AND insured.customer_reference=src.insured_reference"
                        + RECEIVED_FILTER + " AND " + DataScope.policyFilter() + " ORDER BY src.received_at DESC,src.policy_id DESC LIMIT ? OFFSET ?",
                (row, index) -> new ReceivedPolicy(row.getString(1), row.getString(2), row.getString(3), row.getString(4),
                        row.getString(5), row.getString(6), row.getTimestamp(7).toLocalDateTime(), row.getString(8)),
                search, search, search, query.getSize(), query.offset(page));
        return new AdminListPage<>(page, total, rows);
    }

    /** 将合作方的归属标识绑定到已登录账号，并在同一事务补齐历史保单的用户归属。重复提交相同绑定可安全返回。 */
    @Transactional
    public void bind(BindingInput input) {
        if (input.getCompanyId() == null || input.getCompanyId() <= 0) throw new BusinessException(400, "合作方编号不正确");
        long companyId = input.getCompanyId();
        DataScope.current().requireCompany(companyId);
        String customerReference = reference(input.getCustomerReference());
        String phone = input.getPhone();
        login.validatePhone(phone);
        if (jdbc.queryForList("SELECT id FROM insurance_company WHERE id=? FOR UPDATE", Long.class, companyId).isEmpty()) {
            throw new BusinessException(404, "合作方不存在");
        }
        String current = boundPhone(companyId, customerReference);
        if (phone.equals(current)) return;
        if (current != null) throw new BusinessException(409, "该归属标识已绑定到其他账号");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM customer_user WHERE phone=?", Long.class, phone) == 0) {
            throw new BusinessException(404, "该手机号尚未登录用户端");
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM partner_policy_source WHERE company_id=?"
                + " AND (applicant_reference=? OR insured_reference=?)", Long.class, companyId, customerReference, customerReference) == 0) {
            throw new BusinessException(404, "找不到对应的合作保单归属标识");
        }
        jdbc.update("INSERT INTO partner_customer_binding (company_id,customer_reference,phone) VALUES (?,?,?)",
                companyId, customerReference, phone);
        // 使用内部账号的手机号填充保单归属，用户查询和案件提交沿用同一权限判定。
        jdbc.update("UPDATE service_policy SET applicant_phone=?,update_time=CURRENT_TIMESTAMP WHERE id IN"
                + " (SELECT policy_id FROM partner_policy_source WHERE company_id=? AND applicant_reference=?)",
                phone, companyId, customerReference);
        jdbc.update("UPDATE service_policy SET insured_phone=?,update_time=CURRENT_TIMESTAMP WHERE id IN"
                + " (SELECT policy_id FROM partner_policy_source WHERE company_id=? AND insured_reference=?)",
                phone, companyId, customerReference);
    }

    /** 按合作方和用户标识查询已绑定的内部手机号。 */
    private String boundPhone(long companyId, String reference) {
        if (reference == null) return null;
        List<String> phones = jdbc.queryForList("SELECT phone FROM partner_customer_binding WHERE company_id=? AND customer_reference=?",
                String.class, companyId, reference);
        return phones.isEmpty() ? null : phones.get(0);
    }

    /** 允许某一方归属标识为空。有值时仍执行统一格式校验。 */
    private static String optionalReference(String value) {
        return value == null || value.trim().isEmpty() ? null : reference(value);
    }

    /** 校验外部编号或归属标识并统一大小写，保持传输匹配一致。 */
    private static String reference(String value) {
        String result = text(value, 64, "外部编号或归属标识");
        if (!result.matches("[A-Za-z0-9][A-Za-z0-9_.:-]{0,63}")) throw new BusinessException(400, "外部编号或归属标识格式不正确");
        return result.toLowerCase(Locale.ROOT);
    }

    private static String text(String value, int length, String label) {
        String result = value == null ? "" : value.trim();
        if (result.isEmpty() || result.length() > length || result.chars().anyMatch(Character::isISOControl)) {
            throw new BusinessException(400, label + "不正确");
        }
        return result;
    }

    /** 对规范化后的入站业务字段生成摘要，用于识别同一外部编号的内容冲突。 */
    private static String fingerprint(Object... values) {
        StringBuilder text = new StringBuilder();
        for (Object value : values) text.append(Objects.toString(value, "")).append('\u001f');
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    @Data
    public static class IncomingPolicy {
        private String externalPolicyId;
        private String projectCode;
        private String policyNo;
        private String productName;
        private String status;
        private String applicantReference;
        private String insuredReference;
        private LocalDate startDate;
        private LocalDate endDate;
    }

    @Data
    public static class BindingInput {
        private Long companyId;
        private String customerReference;
        private String phone;
    }

    @Value
    public static class Receipt {
        String externalPolicyId;
        boolean replay;
        boolean bound;
    }

    @Value
    public static class PendingBinding {
        long companyId;
        String companyName;
        String customerReference;
    }

    @Value
    public static class ReceivedPolicy {
        String companyName;
        String externalPolicyId;
        String policyNo;
        String productName;
        String projectName;
        String status;
        LocalDateTime receivedAt;
        String bindingStatus;
    }
}
