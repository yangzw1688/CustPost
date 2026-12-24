package com.kaiyun.modules.cases.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.pagination.AdminListQuery;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.LoginService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.cases.dto.CaseProgressUpdate;
import com.kaiyun.modules.cases.dto.CaseReviewInput;
import com.kaiyun.modules.cases.dto.ServiceRecordSaveDTO;
import com.kaiyun.modules.cases.entity.ServiceRecordImage;
import com.kaiyun.modules.cases.service.ServiceRecordService;
import com.kaiyun.modules.cases.service.CaseHistory;
import com.kaiyun.modules.cases.vo.AdminServiceRecordListVO;
import com.kaiyun.modules.cases.vo.CaseAttachmentSummaryVO;
import com.kaiyun.modules.cases.vo.ClaimPushCaseVO;
import com.kaiyun.modules.cases.vo.PaidCaseVO;
import com.kaiyun.modules.cases.vo.ServiceRecordDetailVO;
import com.kaiyun.modules.cases.vo.ServiceRecordListVO;
import com.kaiyun.modules.cases.vo.UserServiceRecordDetailVO;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.CASE_IMAGES;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_MAINTAIN;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_PAID;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_PAY;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_PUSH;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_REVIEW;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_VIEW;
import static com.kaiyun.modules.auth.service.AdminModules.CASES;

@RestController
@RequestMapping("/api/service-record")
public class ServiceRecordController {
    private final ServiceRecordService serviceRecordService;
    private final LoginService login;
    private final AdminPermissionService admins;
    private final CaseHistory history;

    public ServiceRecordController(ServiceRecordService serviceRecordService, LoginService login, AdminPermissionService admins,
                                   CaseHistory history) {
        this.history = history;
        this.serviceRecordService = serviceRecordService;
        this.login = login;
        this.admins = admins;
    }

    /**
     * 提交用户病例表单及附件。归属手机号由当前用户会话确定，重复提交可返回原案件编号。
     *
     * @param dto 病例信息、所选保单和可选的请求编号
     * @param files 随表单上传的 PDF 或图片附件
     * @param request 当前用户的登录会话
     * @return 新建或已提交的案件编号
     */
    @PostMapping("/save")
    public Result<Long> save(ServiceRecordSaveDTO dto,
            @RequestParam(value = "files", required = false) MultipartFile[] files, HttpServletRequest request) throws Exception {
        return Result.success(serviceRecordService.save(dto, files, login.currentUser(request).get("phone")));
    }

    /** 登录用户向本人被要求补件的案件追加附件。 */
    @PostMapping("/{id}/supplement")
    public Result<Void> supplement(@PathVariable Long id, @RequestParam long supplementId,
            @RequestParam("files") MultipartFile[] files, HttpServletRequest request) throws Exception {
        serviceRecordService.supplement(id, supplementId, files, login.currentUser(request).get("phone"));
        return Result.success();
    }

    /** 根据当前用户会话返回其服务记录列表。 */
    @GetMapping("/list")
    public Result<List<ServiceRecordListVO>> mine(HttpServletRequest request) {
        return Result.success(serviceRecordService.serviceRecordlist(login.currentUser(request).get("phone")));
    }

    /** 返回管理端兼容列表接口的案件集合，需要案件查看权限。 */
    @GetMapping("/recordList")
    @RequiresFeature(CASE_VIEW)
    public Result<List<AdminServiceRecordListVO>> list() {
        return Result.success(serviceRecordService.adminList());
    }

    /** 分页查询案件。普通查询、进度维护及领款人审核按所选工作台校验功能权限。 */
    @GetMapping("/page")
    public Result<AdminListPage<AdminServiceRecordListVO>> page(AdminListQuery query,
            @RequestParam(name = "workbench", defaultValue = "") String workbench, HttpServletRequest request) {
        if (query.isReviewPending()) admins.requireFeature(request, CASE_REVIEW);
        else if ("maintain".equals(workbench)) admins.requireAnyFeature(request, CASE_MAINTAIN, CASE_PAY);
        else admins.requireFeature(request, CASE_VIEW);
        return Result.success(serviceRecordService.adminPage(query));
    }

    /** 分页查询已确认线下赔付的完成案件，以赔付确认时间作为日期筛选口径。 */
    @GetMapping("/paid")
    @RequiresFeature(CASE_PAID)
    public Result<AdminListPage<PaidCaseVO>> paid(AdminListQuery query, HttpServletRequest request) {
        admins.requireModule(request, CASES);
        return Result.success(serviceRecordService.paidPage(query));
    }

    /** 列出已有附件的案件及影像数量，需要理赔影像查看权限。 */
    @GetMapping("/attachment-cases")
    @RequiresFeature(CASE_IMAGES)
    public Result<List<CaseAttachmentSummaryVO>> attachmentCases() {
        return Result.success(serviceRecordService.casesWithAttachments());
    }

    /** 列出案件及最近推送任务的状态，需要赔案推送权限。 */
    @GetMapping("/claim-push-cases")
    @RequiresFeature(CASE_PUSH)
    public Result<List<ClaimPushCaseVO>> claimPushCases() {
        return Result.success(serviceRecordService.listClaimPushCases());
    }

    /** 读取指定案件的附件列表，受理赔影像查看权限控制。 */
    @GetMapping("/{id}/attachments")
    @RequiresFeature(CASE_IMAGES)
    public Result<List<ServiceRecordImage>> attachments(@PathVariable("id") Long id) {
        return Result.success(serviceRecordService.listAttachments(id));
    }

    /** 返回用户有权查看的案件详情。使用管理员身份时，按管理端详情权限返回。 */
    @GetMapping("/{id}")
    public Result<?> detail(@PathVariable("id") Long id, HttpServletRequest request) {
        String phone = login.userPhone(request);
        if (phone == null) {
            return manageDetail(id, request);
        }
        ServiceRecordDetailVO detail = serviceRecordService.getDetail(id, phone);
        UserServiceRecordDetailVO view = new UserServiceRecordDetailVO();
        BeanUtils.copyProperties(detail, view);
        if (view.getName() == null || view.getName().trim().isEmpty()) view.setName(detail.getReporterName());
        return Result.success(view);
    }

    /** 为各案件工作台读取详情。附件只有在管理员具备理赔影像权限时返回。 */
    @GetMapping("/manage/{id}")
    public Result<ServiceRecordDetailVO> manageDetail(@PathVariable Long id, HttpServletRequest request) {
        admins.requireAnyFeature(request, CASE_VIEW, CASE_MAINTAIN, CASE_REVIEW, CASE_PAY, CASE_PAID, CASE_PUSH, CASE_IMAGES);
        ServiceRecordDetailVO detail = serviceRecordService.getDetail(id, null, admins.hasFeature(request, CASE_IMAGES));
        detail.setEvents(history.list(id, admins.hasFeature(request, CASE_MAINTAIN) || admins.hasFeature(request, CASE_REVIEW)));
        return Result.success(detail);
    }

    /** 仅审核和维护人员可以追加内部备注，审计日志中仅记录案件编号。 */
    @PostMapping("/manage/{id}/notes")
    @Audited(AuditAction.CASE_NOTE)
    public Result<Void> note(@PathVariable Long id, @RequestParam String remark, HttpServletRequest request) {
        admins.requireAnyFeature(request, CASE_MAINTAIN, CASE_REVIEW);
        PlatformOperationLog.result(request, "案件/" + id, null, null);
        history.note(id, admins.requireAdmin(request).getPhone(), remark);
        return Result.success();
    }

    /** 校验维护或赔付确认权限后保存案件进度。确认赔付与普通进度维护分别授权。 */
    @PutMapping("/manage/{id}/progress")
    @Audited(AuditAction.CASE_PROGRESS)
    public Result<Void> updateProgress(@PathVariable Long id, @RequestBody CaseProgressUpdate input, HttpServletRequest request) {
        admins.requireFeature(request, input.isPaymentConfirmed() ? CASE_PAY : CASE_MAINTAIN);
        String operator = admins.requireAdmin(request).getPhone();
        PlatformOperationLog.result(request, "案件/" + id, null, null);
        serviceRecordService.updateProgress(id, input, operator);
        PlatformOperationLog.details(request, input.isPaymentConfirmed() ? "确认线下赔付完成" : "案件状态：" + input.getExpectedStatus() + " → " + input.getStatus());
        return Result.success();
    }

    /** 登记赔付金额、驳回意见或补件要求。要求补件时保留后续审核机会。 */
    @PutMapping("/manage/{id}/review")
    @Audited(AuditAction.CASE_REVIEW)
    @RequiresFeature(CASE_REVIEW)
    public Result<Void> review(@PathVariable Long id, @RequestBody CaseReviewInput input, HttpServletRequest request) {
        admins.requireModule(request, CASES);
        String operator = admins.requireAdmin(request).getPhone();
        PlatformOperationLog.result(request, "案件/" + id, null, null);
        serviceRecordService.review(id, input, operator);
        String outcome = "APPROVED".equals(input.getDecision()) ? "审核通过，待线下赔付" : "审核驳回";
        PlatformOperationLog.details(request, "SUPPLEMENT".equals(input.getDecision()) ? "要求补充材料" : outcome);
        return Result.success();
    }
}
