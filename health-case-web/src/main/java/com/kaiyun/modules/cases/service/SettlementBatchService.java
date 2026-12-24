package com.kaiyun.modules.cases.service;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.pagination.AdminPageQuery;
import com.kaiyun.modules.auth.service.DataScope;
import com.kaiyun.modules.cases.dto.SettlementQuery;
import com.kaiyun.modules.cases.mapper.ServiceRecordMapper;
import com.kaiyun.modules.cases.service.SettlementReconciliationService.Reconciliation;
import com.kaiyun.modules.cases.vo.SettlementBatch;
import com.kaiyun.modules.cases.vo.SettlementRow;
import org.apache.ibatis.cursor.Cursor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class SettlementBatchService {
    private final JdbcTemplate jdbc;
    private final ServiceRecordMapper records;
    private final SettlementExportService exports;
    private final SettlementReconciliationService reconciliation;

    public SettlementBatchService(JdbcTemplate jdbc, ServiceRecordMapper records, SettlementExportService exports,
                                  SettlementReconciliationService reconciliation) {
        this.jdbc = jdbc;
        this.records = records;
        this.exports = exports;
        this.reconciliation = reconciliation;
    }

    /** 批次为不可拆分的财务快照。必须拥有全部明细的权限才能看到汇总、账单及差异。 */
    private String visible() {
        DataScope scope = DataScope.current();
        if (scope.unrestricted()) return "1=1";
        return "EXISTS (SELECT 1 FROM settlement_item i WHERE i.batch_no=b.batch_no)"
                + " AND NOT EXISTS (SELECT 1 FROM settlement_item i WHERE i.batch_no=b.batch_no AND NOT ("
                + scope.projects("i.project_id") + "))";
    }

    public AdminListPage<SettlementBatch> history(AdminPageQuery query, String keyword, String status) {
        String from = " FROM settlement_batch b WHERE " + visible()
                + " AND (?='' OR b.status=?) AND (LOCATE(?,b.batch_no)>0 OR LOCATE(?,b.insurer_name)>0)";
        long total = jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class, status, status, keyword, keyword);
        int page = query.pageWithin(total);
        return new AdminListPage<>(page, total, jdbc.query("SELECT b.*" + from
                + " ORDER BY b.created_at DESC,b.batch_no DESC LIMIT ? OFFSET ?",
                new BeanPropertyRowMapper<>(SettlementBatch.class), status, status, keyword, keyword, query.getSize(), query.offset(page)));
    }

    private SettlementBatch require(String no, Integer revision) {
        List<SettlementBatch> list = jdbc.query("SELECT b.* FROM settlement_batch b WHERE b.batch_no=? AND "
                        + visible() + (revision == null ? "" : " FOR UPDATE"),
                new BeanPropertyRowMapper<>(SettlementBatch.class), no);
        if (list.isEmpty()) throw new BusinessException(404, "结算批次不存在或不在授权范围");
        SettlementBatch batch = list.get(0);
        if (revision != null && revision != batch.getRevision()) throw conflict();
        return batch;
    }

    public SettlementBatch detail(String no) {
        SettlementBatch batch = require(no, null);
        batch.setDifferences(jdbc.query("SELECT * FROM settlement_difference WHERE batch_no=? AND round_no=?"
                        + " ORDER BY CASE WHEN resolution IS NULL THEN 0 ELSE 1 END,case_id",
                new BeanPropertyRowMapper<>(SettlementBatch.Difference.class), no, batch.getRoundNo()));
        batch.setEvents(jdbc.query("SELECT action_name,actor,remark,created_at FROM settlement_event WHERE batch_no=? ORDER BY id DESC",
                new BeanPropertyRowMapper<>(SettlementBatch.Event.class), no));
        return batch;
    }

    /** 只允许单家公司建批。active_case 唯一索引在并发、日期交叠和项目交叠时仍能阻止重复结算。 */
    @Transactional(rollbackFor = Exception.class)
    public String create(SettlementQuery query, String actor) throws IOException {
        query.validate();
        query.setName("");
        query.setPolicyNo("");
        List<SettlementRow> rows = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        try (Cursor<SettlementRow> cursor = records.selectSettlementRows(query)) {
            for (SettlementRow row : cursor) {
                if (rows.size() >= SettlementReconciliationService.MAX_ROWS) {
                    throw new BusinessException(400, "单批最多 10000 笔，请缩小日期或项目范围");
                }
                if (row.getInsurerId() == null || row.getProjectId() == null
                        || !rows.isEmpty() && !rows.get(0).getInsurerId().equals(row.getInsurerId())) {
                    throw new BusinessException(400, "请按单一保险公司生成批次，未归属项目的案件不能结算");
                }
                total = total.add(row.getPayoutAmount());
                rows.add(row);
            }
        }
        if (rows.isEmpty()) throw new BusinessException(400, "当前范围没有已赔付案件");
        SettlementRow first = rows.get(0);
        String no = "JS" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(java.util.Locale.ROOT);
        jdbc.update("INSERT INTO settlement_batch(batch_no,insurer_id,insurer_name,project_id,project_name,date_from,date_to,"
                        + "system_count,system_total,status,created_by) VALUES(?,?,?,?,?,?,?,?,?,'DRAFT',?)",
                no, first.getInsurerId(), first.getInsurerName(), query.getProjectId(),
                query.getProjectId() == null ? null : first.getProjectName(), query.getFrom(), query.getTo(), rows.size(), total, actor);
        List<Object[]> values = new ArrayList<>();
        for (SettlementRow row : rows) {
            values.add(new Object[]{no, row.getCaseId(), row.getCaseId(), row.getPolicyNo(), row.getProjectId(),
                    row.getProjectCode(), row.getProjectName(), row.getInsurerCode(), row.getPayoutAmount(), row.getPaymentConfirmedAt()});
        }
        try {
            jdbc.batchUpdate("INSERT INTO settlement_item(batch_no,case_id,active_case,policy_no,project_id,project_code,"
                    + "project_name,insurer_code,payout_amount,payment_confirmed_at) VALUES(?,?,?,?,?,?,?,?,?,?)", values);
        } catch (DuplicateKeyException duplicate) {
            throw new BusinessException(409, "存在已纳入其他批次的案件，请查看历史账单或调整范围");
        }
        event(no, "CREATE", actor, "系统账单 " + rows.size() + " 笔");
        return no;
    }

    private static final String ITEM_ROWS = "SELECT i.*,b.insurer_name,b.insurer_id FROM settlement_item i"
            + " JOIN settlement_batch b ON b.batch_no=i.batch_no WHERE i.batch_no=? ORDER BY i.payment_confirmed_at,i.case_id";

    /** 详情与历史导出共用快照，核对人员无需下载即可逐笔检查。 */
    public AdminListPage<SettlementRow> pageItems(String no, AdminPageQuery query) {
        int count = require(no, null).getSystemCount();
        int page = query.pageWithin(count);
        return new AdminListPage<>(page, count, jdbc.query(ITEM_ROWS + " LIMIT ? OFFSET ?",
                new BeanPropertyRowMapper<>(SettlementRow.class), no, query.getSize(), query.offset(page)));
    }

    private List<SettlementRow> items(String no) {
        return jdbc.query(ITEM_ROWS, new BeanPropertyRowMapper<>(SettlementRow.class), no);
    }

    /** 从快照重新生成 Excel，不再依赖当前项目、保单名称或赔付金额。 */
    public byte[] download(String no, boolean differences) throws IOException {
        if (differences) return exports.writeDifferences(detail(no));
        SettlementBatch batch = require(no, null);
        SettlementQuery query = new SettlementQuery();
        query.setFrom(batch.getDateFrom());
        query.setTo(batch.getDateTo());
        query.setInsurerId(batch.getInsurerId());
        query.setProjectId(batch.getProjectId());
        return exports.write(query, items(no), no).getContent();
    }

    /** 重传会创建新的核对轮次，旧轮次的差异与处理意见保留在原记录上。 */
    @Transactional(rollbackFor = Exception.class)
    public void compare(String no, int revision, MultipartFile file, String actor) throws IOException {
        SettlementBatch batch = require(no, revision);
        if (!editable(batch)) throw conflict();
        Reconciliation result = reconciliation.compare(items(no), file);
        int round = batch.getRoundNo() + 1;
        List<Object[]> values = new ArrayList<>();
        result.getDifferences().forEach(diff -> values.add(new Object[]{no, round, Long.valueOf(diff.getCaseId()),
                diff.getType().name(), diff.getSystemAmount(), diff.getPartnerAmount()}));
        if (!values.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO settlement_difference(batch_no,round_no,case_id,difference_type,system_amount,"
                    + "partner_amount) VALUES(?,?,?,?,?,?)", values);
        }
        jdbc.update("UPDATE settlement_batch SET round_no=?,partner_count=?,partner_total=?,matched_count=?,"
                        + "difference_count=?,pending_count=?,status=?,revision=revision+1 WHERE batch_no=?",
                round, result.getPartnerCount(), result.getPartnerTotal(), result.getMatchedCount(), values.size(), values.size(),
                values.isEmpty() ? "READY" : "DISPUTED", no);
        event(no, "COMPARE", actor, "第 " + round + " 次核对，合作方 " + result.getPartnerCount()
                + " 笔，合计 " + result.getPartnerTotal().toPlainString() + " 元，差异 " + values.size() + " 笔");
    }

    private boolean editable(SettlementBatch batch) {
        String state = batch.getStatus();
        return "DRAFT".equals(state) || "DISPUTED".equals(state) || "READY".equals(state);
    }

    /** 行锁与版本号阻止旧页面覆盖本轮核对结果。撤销确认不会释放案件，只有作废才允许重新建批。 */
    @Transactional
    public void act(String no, int revision, String action, Long caseId, String remark, String actor) {
        SettlementBatch batch = require(no, revision);
        String state = batch.getStatus();
        String text = remark == null ? "" : remark.trim();
        if (text.length() > 500 || (!"CONFIRM".equals(action) && text.isEmpty())) {
            throw new BusinessException(400, "请填写 1 至 500 字的处理意见或确认依据");
        }
        String next;
        int pending = batch.getPendingCount();
        if ("RESOLVE".equals(action) && "DISPUTED".equals(state)) {
            if (caseId == null || jdbc.update("UPDATE settlement_difference SET resolution=?,resolved_by=?,"
                    + "resolved_at=CURRENT_TIMESTAMP WHERE batch_no=? AND round_no=? AND case_id=? AND resolution IS NULL",
                    text, actor, no, batch.getRoundNo(), caseId) != 1) throw conflict();
            text = "案件 " + caseId + " · " + text;
            next = --pending == 0 ? "READY" : "DISPUTED";
        } else if ("CONFIRM".equals(action) && "READY".equals(state) && pending == 0 && batch.getRoundNo() > 0) {
            next = "CONFIRMED";
        } else if ("ARCHIVE".equals(action) && "CONFIRMED".equals(state)) {
            next = "ARCHIVED";
        } else if ("REOPEN".equals(action) && ("CONFIRMED".equals(state) || "ARCHIVED".equals(state))) {
            next = "READY";
        } else if ("VOID".equals(action) && editable(batch)) {
            jdbc.update("UPDATE settlement_item SET active_case=NULL WHERE batch_no=?", no);
            next = "VOID";
        } else throw conflict();
        jdbc.update("UPDATE settlement_batch SET status=?,pending_count=?,revision=revision+1 WHERE batch_no=?", next, pending, no);
        event(no, action, actor, text);
    }

    private void event(String no, String action, String actor, String remark) {
        jdbc.update("INSERT INTO settlement_event(batch_no,action_name,actor,remark) VALUES(?,?,?,?)", no, action, actor, remark);
    }

    private BusinessException conflict() {
        return new BusinessException(409, "批次状态或核对结果已更新，请刷新后重试");
    }
}
