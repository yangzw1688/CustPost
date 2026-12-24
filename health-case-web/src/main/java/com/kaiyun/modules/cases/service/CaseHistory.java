package com.kaiyun.modules.cases.service;

import com.kaiyun.modules.auth.service.DataScope;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.modules.cases.vo.CaseEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CaseHistory {
    private final JdbcTemplate jdbc;

    public CaseHistory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 流转记录和案件状态共用调用方事务。 */
    public void append(long caseId, String type, String previous, String next, String actor, String remark) {
        jdbc.update("INSERT INTO case_event (case_id, event_type, previous_status, next_status, actor, remark) "
                + "VALUES (?, ?, ?, ?, ?, ?)", caseId, type, previous, next, actor, remark);
    }

    /** 在案件行锁内检查当前补件轮次，避免旧页面提交到新一轮审核。 */
    public Long latestRequest(long caseId) {
        return jdbc.queryForObject("SELECT MAX(id) FROM case_event WHERE case_id=? AND event_type='REQUEST'",
                Long.class, caseId);
    }

    /** 备注独立保存，不写入用户可见的处理结果。 */
    @Transactional
    public void note(long caseId, String actor, String text) {
        String remark = text == null ? "" : text.trim();
        if (remark.isEmpty() || remark.length() > 500) throw new BusinessException(400, "请填写 1 至 500 字的内部备注");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM service_record WHERE id=? AND " + DataScope.current().policies("policy_id"), Integer.class, caseId) == 0) {
            throw new BusinessException(404, "案件不存在");
        }
        append(caseId, "NOTE", null, null, actor, remark);
    }

    /** 仅在管理端详情中使用。 */
    public List<CaseEvent> list(long caseId, boolean includeNotes) {
        return jdbc.query("SELECT id, event_type, previous_status, next_status, actor, remark, created_at "
                + "FROM case_event WHERE case_id=?" + (includeNotes ? "" : " AND event_type <> 'NOTE'") + " ORDER BY id",
                (row, index) -> new CaseEvent(row.getLong("id"), row.getString("event_type"),
                        row.getString("previous_status"), row.getString("next_status"), row.getString("actor"),
                        row.getString("remark"), row.getTimestamp("created_at").toLocalDateTime()), caseId);
    }
}
