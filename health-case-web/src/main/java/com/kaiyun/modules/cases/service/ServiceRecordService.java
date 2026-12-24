package com.kaiyun.modules.cases.service;

import com.kaiyun.modules.cases.dto.ServiceRecordSaveDTO;
import com.kaiyun.modules.cases.dto.CaseProgressUpdate;
import com.kaiyun.modules.cases.dto.CaseReviewInput;
import com.kaiyun.common.pagination.AdminListQuery;
import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.modules.cases.entity.ServiceRecordImage;
import com.kaiyun.modules.cases.vo.AdminServiceRecordListVO;
import com.kaiyun.modules.cases.vo.CaseAttachmentSummaryVO;
import com.kaiyun.modules.cases.vo.ClaimPushCaseVO;
import com.kaiyun.modules.cases.vo.PaidCaseVO;
import com.kaiyun.modules.cases.vo.ServiceRecordDetailVO;
import com.kaiyun.modules.cases.vo.ServiceRecordListVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ServiceRecordService {

    /**
     * 校验本人保单和上传资料并保存病例。使用同一编号重传相同资料时，可复用已保存的案件编号。
     *
     * @param dto 病例表单、关联保单及可选的提交编号
     * @param files PDF 或图片附件
     * @param loginPhone 已验证的用户会话手机号
     * @return 已保存的案件编号
     * @throws java.lang.Exception 当附件读写或病例持久化失败时抛出
     */
    Long save(
            ServiceRecordSaveDTO dto,
            MultipartFile[] files,
            String loginPhone
    ) throws Exception;

    /** 为本人当前一轮补件追加资料，提交成功后重新进入待审核。 */
    void supplement(Long id, long supplementId, MultipartFile[] files, String phone) throws Exception;

    /** 按当前用户手机号查询其服务记录，按创建时间倒序返回。 */
    List<ServiceRecordListVO> serviceRecordlist(String phone);

    /** 返回管理端完整案件列表，供兼容接口使用。 */
    List<AdminServiceRecordListVO> adminList();

    /** 按管理员提交的查询条件分页读取案件，包含工作台特定筛选。 */
    AdminListPage<AdminServiceRecordListVO> adminPage(AdminListQuery query);

    /** 以线下赔付确认时间筛选已完成赔付案件并分页返回。 */
    AdminListPage<PaidCaseVO> paidPage(AdminListQuery query);


    /** 返回存在附件的案件及其附件数量。 */
    List<CaseAttachmentSummaryVO> casesWithAttachments();

    /** 返回案件及最近推送任务信息，供管理员查询推送概览。 */
    List<ClaimPushCaseVO> listClaimPushCases();

    /** 从给定案件编号中返回当前实际存在的编号。 */
    List<Long> existingCaseIds(List<Long> ids);

    /** 按业务排序读取指定案件附件，为私有 OBS 文件生成临时链接。 */
    List<ServiceRecordImage> listAttachments(Long id);

    /**
     * 按案件编号和所属手机号读取包含附件的案件详情。
     *
     * @param id 案件编号
     * @param phone 当前用户手机号，管理端可传空值
     * @return 通过归属校验的案件详情
     */
    ServiceRecordDetailVO getDetail(Long id, String phone);
    /** 读取案件详情，附加用户归属约束，并按调用方权限决定是否返回附件。 */
    ServiceRecordDetailVO getDetail(Long id, String phone, boolean includeAttachments);

    /** 更新案件进度和备注。确认线下赔付时还需存在有效的审核及赔付金额。 */
    void updateProgress(Long id, CaseProgressUpdate input, String operator);
    /** 审核领款人信息，保存通过金额或驳回意见并推进案件状态。 */
    void review(Long id, CaseReviewInput input, String operator);
}
