package com.kaiyun.modules.cases.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kaiyun.modules.cases.entity.ServiceRecord;
import com.kaiyun.modules.cases.dto.SettlementQuery;
import com.kaiyun.common.pagination.AdminListQuery;
import com.kaiyun.modules.cases.vo.AdminServiceRecordListVO;
import com.kaiyun.modules.cases.vo.CaseAttachmentSummaryVO;
import com.kaiyun.modules.cases.vo.ClaimPushCaseVO;
import com.kaiyun.modules.cases.vo.PaidCaseVO;
import com.kaiyun.modules.cases.vo.ServiceRecordDetailVO;
import com.kaiyun.modules.cases.vo.SettlementRow;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.cursor.Cursor;

import java.util.List;

public interface ServiceRecordMapper extends BaseMapper<ServiceRecord> {
    /** 联查案件、归属保单及赔付审核信息。案件归属由调用方校验。 */
    ServiceRecordDetailVO selectDetailById(@Param("id") Long id);

    /** 按案件编号读取并锁定当前状态和处理备注。 */
    @Select("SELECT id, phone, status, process_remark FROM service_record r WHERE r.id = #{id} AND ${@com.kaiyun.modules.auth.service.DataScope@recordFilter()} FOR UPDATE")
    ServiceRecord selectProgressForUpdate(@Param("id") Long id);

    /** 读取管理端兼容列表所需的案件及关联业务字段。 */
    List<AdminServiceRecordListVO> selectAdminList();
    /** 统计管理端案件筛选条件匹配的总数。 */
    long countAdminPage(@Param("query") AdminListQuery query);
    /** 按指定条件和偏移量读取一页管理端案件。 */
    List<AdminServiceRecordListVO> selectAdminPage(@Param("query") AdminListQuery query, @Param("offset") long offset);
    /** 统计确认赔付且满足台账筛选的案件数量。 */
    long countPaidCases(@Param("query") AdminListQuery query);
    /** 按赔付确认时间倒序读取一页台账案件。 */
    List<PaidCaseVO> selectPaidCases(@Param("query") AdminListQuery query, @Param("offset") long offset);
    /** 统计当前结算范围内的案件。 */
    long countSettlementRows(@Param("query") SettlementQuery query);
    /** 按赔付确认时间倒序分页读取结算案件。 */
    List<SettlementRow> selectSettlementPage(@Param("query") SettlementQuery query, @Param("offset") long offset);
    /** 按结算范围顺序打开明细游标。须在事务内消费并关闭游标。 */
    Cursor<SettlementRow> selectSettlementRows(@Param("query") SettlementQuery query);

    /** 按案件汇总已保存的附件数量，仅返回有附件的案件。 */
    @Select("SELECT r.id, r.name, r.case_title, r.create_time, COUNT(f.id) AS attachment_count "
            + "FROM service_record r JOIN service_record_image f ON f.service_record_id = r.id "
            + "WHERE ${@com.kaiyun.modules.auth.service.DataScope@recordFilter()} GROUP BY r.id, r.name, r.case_title, r.create_time ORDER BY r.create_time DESC, r.id DESC")
    List<CaseAttachmentSummaryVO> selectCasesWithAttachments();

    /** 读取案件及最新推送任务，标记是否已有活动任务。 */
    @Select("SELECT r.id, r.case_title, r.status, r.create_time, p.policy_no, r.name AS patient_name, "
            + "COALESCE(NULLIF(p.insured_name, ''), NULLIF(i.name, '')) AS insured_name, "
            + "t.task_id AS push_task_id, t.status AS push_status, t.attempts AS push_attempts, t.last_error AS push_error, t.trigger_type AS push_trigger, "
            + "t.case_status AS push_case_status, EXISTS (SELECT 1 FROM case_push_task a WHERE a.case_id=r.id "
            + "AND a.status IN ('QUEUED','RUNNING','RETRY_WAIT')) AS active_push "
            + "FROM service_record r LEFT JOIN service_insured i ON i.id = r.insured_id "
            + "LEFT JOIN service_policy p ON p.id = r.policy_id "
            + "LEFT JOIN case_push_task t ON t.task_order = (SELECT MAX(h.task_order) FROM case_push_task h WHERE h.case_id=r.id) "
            + "WHERE ${@com.kaiyun.modules.auth.service.DataScope@recordFilter()} ORDER BY r.create_time DESC, r.id DESC")
    List<ClaimPushCaseVO> selectClaimPushCases();
}
