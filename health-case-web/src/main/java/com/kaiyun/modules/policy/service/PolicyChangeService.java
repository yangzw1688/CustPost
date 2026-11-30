package com.kaiyun.modules.policy.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.pagination.AdminPageQuery;
import com.kaiyun.modules.policy.entity.ServicePolicy;
import com.kaiyun.modules.policy.entity.ServicePolicyOperationLog;
import com.kaiyun.modules.policy.mapper.ServicePolicyMapper;
import com.kaiyun.modules.policy.mapper.ServicePolicyOperationLogMapper;
import lombok.Data;
import lombok.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Service
public class PolicyChangeService {
    private static final String PENDING = "PENDING";
    private static final String APPROVED = "APPROVED";
    private static final String REJECTED = "REJECTED";
    private static final List<String> POLICY_STATUSES = Arrays.asList("ACTIVE", "PENDING", "EXPIRED", "CANCELLED");

    private final JdbcTemplate jdbc;
    private final ServicePolicyMapper policies;
    private final ServicePolicyOperationLogMapper logs;
    private final ObjectMapper json;

    public PolicyChangeService(JdbcTemplate jdbc, ServicePolicyMapper policies,
            ServicePolicyOperationLogMapper logs, ObjectMapper json) {
        this.jdbc = jdbc;
        this.policies = policies;
        this.logs = logs;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public AdminListPage<Change> page(AdminPageQuery query, String status, String submittedBy) {
        List<Object> args = new ArrayList<>();
        String where = " WHERE 1=1";
        if (status != null && !status.isEmpty()) {
            if (!Arrays.asList(PENDING, APPROVED, REJECTED).contains(status)) {
                throw new BusinessException(400, "审核状态不正确");
            }
            where += " AND status=?";
            args.add(status);
        }
        if (submittedBy != null) {
            where += " AND submitted_by=?";
            args.add(submittedBy);
        }
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM policy_change_request" + where, Long.class,
                args.toArray());
        int page = query.pageWithin(total);
        args.add(query.getSize());
        args.add(query.offset(page));
        return new AdminListPage<>(page, total, jdbc.query("SELECT * FROM policy_change_request" + where
                + " ORDER BY id DESC LIMIT ? OFFSET ?", this::readChange, args.toArray()));
    }

    @Transactional(readOnly = true)
    public EditablePolicy editablePolicy(long id) {
        ServicePolicy policy = policies.selectById(id);
        if (policy == null) {
            throw new BusinessException(404, "保单不存在");
        }
        return new EditablePolicy(policy.getPolicyNo(), fieldsOf(policy));
    }

    @Transactional
    public void submit(long policyId, Submission input, String operator) {
        String reason = remark(input.getReason(), true, "变更原因");
        Fields proposed = proposedFields(input.getProposed());
        ServicePolicy policy = lockPolicy(policyId);
        Fields current = fieldsOf(policy);
        if (!current.equals(normalize(input.getOriginal()))) {
            throw new BusinessException(409, "保单已发生变化，请重新加载后再提交");
        }
        if (!Objects.equals(current.getStatus(), proposed.getStatus())
                && !POLICY_STATUSES.contains(proposed.getStatus())) {
            throw new BusinessException(400, "请选择有效的保单状态");
        }
        if (current.equals(proposed)) {
            throw new BusinessException(400, "请至少修改一项保单资料");
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM policy_change_request WHERE policy_id=? AND status=?",
                Integer.class, policyId, PENDING) > 0) {
            throw new BusinessException(409, "该保单已有待审核的变更");
        }
        jdbc.update(
                "INSERT INTO policy_change_request (policy_id,policy_no,before_json,after_json,reason,status,submitted_by)"
                        + " VALUES (?,?,?,?,?,?,?)",
                policyId, policy.getPolicyNo(), encode(current), encode(proposed), reason, PENDING, operator);
        log(policyId, "CHANGE_REQUEST", "提交保单变更，等待审核", operator);
    }

    @Transactional
    public void decide(long id, Decision input, String operator) {
        String status = input.getStatus();
        if (!APPROVED.equals(status) && !REJECTED.equals(status)) {
            throw new BusinessException(400, "请选择审核结果");
        }
        String reviewRemark = remark(input.getRemark(), REJECTED.equals(status), "审核意见");
        Change entry = requireChange(id);
        if (APPROVED.equals(status)) {
            // 提交和审批按相同顺序持有保单行锁，以串行化同一保单的变更。
            ServicePolicy policy = lockPolicy(entry.getPolicyId());
            if (!fieldsOf(policy).equals(entry.getOriginal())) {
                throw new BusinessException(409, "保单资料已变化，请驳回本次申请并重新提交");
            }
        }
        int decided = jdbc
                .update("UPDATE policy_change_request SET status=?,reviewed_by=?,reviewed_at=CURRENT_TIMESTAMP,"
                        + "review_remark=? WHERE id=? AND status=?", status, operator, reviewRemark, id, PENDING);
        if (decided != 1) {
            throw new BusinessException(409, "该变更已审核，请刷新列表");
        }
        if (APPROVED.equals(status)) {
            Fields change = entry.getProposed();
            int updated = policies.update(null, new LambdaUpdateWrapper<ServicePolicy>()
                    .eq(ServicePolicy::getId, entry.getPolicyId())
                    .set(ServicePolicy::getProductName, change.getProductName())
                    .set(ServicePolicy::getStatus, change.getStatus())
                    .set(ServicePolicy::getPremium, change.getPremium())
                    .set(ServicePolicy::getStartDate, change.getStartDate())
                    .set(ServicePolicy::getEndDate, change.getEndDate())
                    .set(ServicePolicy::getUpdateTime, LocalDateTime.now()));
            if (updated != 1) {
                throw new IllegalStateException("保单变更未能保存");
            }
        }
        log(entry.getPolicyId(), "AUDIT", APPROVED.equals(status) ? "保单变更审核通过" : "保单变更已驳回", operator);
    }

    private ServicePolicy lockPolicy(long id) {
        ServicePolicy policy = policies.selectOne(new LambdaQueryWrapper<ServicePolicy>()
                .eq(ServicePolicy::getId, id).last("FOR UPDATE"));
        if (policy == null) {
            throw new BusinessException(404, "保单不存在");
        }
        return policy;
    }

    private Change requireChange(long id) {
        List<Change> rows = jdbc.query("SELECT * FROM policy_change_request WHERE id=?", this::readChange, id);
        if (rows.isEmpty()) {
            throw new BusinessException(404, "变更申请不存在");
        }
        Change change = rows.get(0);
        if (!PENDING.equals(change.getStatus())) {
            throw new BusinessException(409, "该变更已审核，请刷新列表");
        }
        return change;
    }

    private Change readChange(ResultSet row, int index) throws SQLException {
        return new Change(row.getLong("id"), row.getLong("policy_id"), row.getString("policy_no"),
                decode(row.getString("before_json")), decode(row.getString("after_json")), row.getString("reason"),
                row.getString("status"), row.getString("submitted_by"),
                row.getObject("submitted_at", LocalDateTime.class),
                row.getString("reviewed_by"), row.getObject("reviewed_at", LocalDateTime.class),
                row.getString("review_remark"));
    }

    private void log(long policyId, String type, String content, String operator) {
        ServicePolicyOperationLog log = new ServicePolicyOperationLog();
        log.setPolicyId(policyId);
        log.setOperationType(type);
        log.setOperationContent(content);
        log.setOperator(operator);
        log.setCreateTime(LocalDateTime.now());
        if (logs.insert(log) != 1) {
            throw new IllegalStateException("保单操作记录未能保存");
        }
    }

    private String encode(Fields fields) {
        try {
            return json.writeValueAsString(fields);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("保单变更无法保存", failure);
        }
    }

    private Fields decode(String value) {
        try {
            return normalize(json.readValue(value, Fields.class));
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("保单变更无法读取", failure);
        }
    }

    private static Fields proposedFields(Fields input) {
        Fields fields = normalize(input);
        if (fields == null || fields.productName == null || fields.productName.trim().isEmpty()
                || fields.productName.length() > 200) {
            throw new BusinessException(400, "保险产品名称须为 1 至 200 个字符");
        }
        fields.productName = fields.productName.trim();
        BigDecimal premium = fields.premium;
        if (premium != null && (premium.signum() < 0 || premium.scale() > 2
                || premium.compareTo(new BigDecimal("10000000000")) >= 0)) {
            throw new BusinessException(400, "保费须为非负金额，最多两位小数");
        }
        if (outOfRange(fields.startDate) || outOfRange(fields.endDate)
                || fields.startDate != null && fields.endDate != null && fields.endDate.isBefore(fields.startDate)) {
            throw new BusinessException(400, "请填写有效的保险期间，失效日期不能早于生效日期");
        }
        return fields;
    }

    private static boolean outOfRange(LocalDate date) {
        return date != null && (date.getYear() < 1000 || date.getYear() > 9999);
    }

    private static String remark(String value, boolean required, String label) {
        String result = value == null ? "" : value.trim();
        if (required && result.isEmpty()) {
            throw new BusinessException(400, "请填写" + label);
        }
        if (result.length() > 200) {
            throw new BusinessException(400, label + "最多 200 个字符");
        }
        return result;
    }

    private static Fields fieldsOf(ServicePolicy policy) {
        Fields fields = new Fields();
        fields.setProductName(policy.getProductName());
        fields.setStatus(policy.getStatus());
        fields.setPremium(policy.getPremium());
        fields.setStartDate(policy.getStartDate());
        fields.setEndDate(policy.getEndDate());
        return normalize(fields);
    }

    private static Fields normalize(Fields fields) {
        if (fields != null && fields.premium != null) {
            fields.premium = fields.premium.stripTrailingZeros();
        }
        return fields;
    }

    @Data
    public static class Fields {
        private String productName;
        private String status;
        private BigDecimal premium;
        private LocalDate startDate;
        private LocalDate endDate;
    }

    @Data
    public static class Submission {
        private Fields original;
        private Fields proposed;
        private String reason;
    }

    @Data
    public static class Decision {
        private String status;
        private String remark;
    }

    @Value
    public static class EditablePolicy {
        String policyNo;
        Fields fields;
    }

    @Value
    public static class Change {
        long id;
        long policyId;
        String policyNo;
        Fields original;
        Fields proposed;
        String reason;
        String status;
        String submittedBy;
        LocalDateTime submittedAt;
        String reviewedBy;
        LocalDateTime reviewedAt;
        String reviewRemark;
    }
}
