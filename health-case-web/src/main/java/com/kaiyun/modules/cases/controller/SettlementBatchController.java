package com.kaiyun.modules.cases.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.pagination.AdminPageQuery;
import com.kaiyun.common.web.ExcelDownload;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.cases.dto.SettlementQuery;
import com.kaiyun.modules.cases.service.SettlementBatchService;
import com.kaiyun.modules.cases.vo.SettlementBatch;
import com.kaiyun.modules.cases.vo.SettlementRow;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.CASE_SETTLEMENT_CONFIRM;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_SETTLEMENT_EXPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_SETTLEMENT_RECONCILE;

@RestController
@RequestMapping("/api/service-record/settlement/batches")
public class SettlementBatchController {
    private final SettlementBatchService batches;
    private final AdminPermissionService admins;

    public SettlementBatchController(SettlementBatchService batches, AdminPermissionService admins) {
        this.batches = batches;
        this.admins = admins;
    }

    /** 查询当前数据范围内的批次，按批次号、保险公司和状态筛选。 */
    @GetMapping
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    public Result<AdminListPage<SettlementBatch>> history(AdminPageQuery query,
            @RequestParam(defaultValue = "") String keyword, @RequestParam(defaultValue = "") String status) {
        return Result.success(batches.history(query, keyword.trim(), status));
    }

    /** 读取当前轮次的差异及所有批次操作记录。 */
    @GetMapping("/{no}")
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    public Result<SettlementBatch> detail(@PathVariable String no) {
        return Result.success(batches.detail(no));
    }

    /** 仅允许查询完整授权批次的明细。 */
    @GetMapping("/{no}/items")
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    public Result<AdminListPage<SettlementRow>> items(@PathVariable String no, AdminPageQuery query) {
        return Result.success(batches.pageItems(no, query));
    }

    /** 根据赔付确认区间生成批次，返回可用于重新打开详情的批次号。 */
    @PostMapping
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    @Audited(AuditAction.CASE_SETTLEMENT_RECONCILE)
    public Result<String> create(SettlementQuery query, HttpServletRequest request) throws IOException {
        String no = batches.create(query, admins.requireAdmin(request).getPhone());
        audit(request, no, "生成批次");
        return Result.success(no);
    }

    /** 核对指定批次，不保留合作方上传的原始文件。 */
    @PostMapping("/{no}/compare")
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    @Audited(AuditAction.CASE_SETTLEMENT_RECONCILE)
    public Result<Void> compare(@PathVariable String no, @RequestParam int revision,
            @RequestParam MultipartFile file, HttpServletRequest request) throws IOException {
        batches.compare(no, revision, file, admins.requireAdmin(request).getPhone());
        audit(request, no, "核对合作方账单");
        return Result.success();
    }

    /** 逐笔处理差异，或按批次确认、归档、撤销确认、作废。 */
    @PostMapping("/{no}/actions")
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    @Audited(AuditAction.CASE_SETTLEMENT_RECONCILE)
    public Result<Void> act(@PathVariable String no, @RequestParam int revision, @RequestParam String action,
            @RequestParam(required = false) Long caseId, @RequestParam(defaultValue = "") String remark,
            HttpServletRequest request) {
        if (!"RESOLVE".equals(action)) admins.requireFeature(request, CASE_SETTLEMENT_CONFIRM);
        batches.act(no, revision, action, caseId, remark, admins.requireAdmin(request).getPhone());
        audit(request, no, action);
        return Result.success();
    }

    /** 历史账单与差异文件同时受核对和导出权限限制。 */
    @GetMapping("/{no}/export")
    @RequiresFeature({CASE_SETTLEMENT_RECONCILE, CASE_SETTLEMENT_EXPORT})
    @Audited(AuditAction.CASE_SETTLEMENT_EXPORT)
    public ResponseEntity<byte[]> export(@PathVariable String no, @RequestParam(defaultValue = "false") boolean differences,
            HttpServletRequest request) throws IOException {
        byte[] bytes = batches.download(no, differences);
        audit(request, no, differences ? "导出差异" : "下载历史账单");
        return ExcelDownload.attachment(no + (differences ? "-diff" : "") + ".xlsx", bytes);
    }

    private void audit(HttpServletRequest request, String no, String action) {
        PlatformOperationLog.result(request, "结算批次/" + no, null, null);
        PlatformOperationLog.details(request, action);
    }
}
