package com.kaiyun.modules.cases.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.web.ExcelDownload;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.cases.dto.SettlementQuery;
import com.kaiyun.modules.cases.service.SettlementExportService;
import com.kaiyun.modules.cases.service.SettlementExportService.ProjectOption;
import com.kaiyun.modules.cases.service.SettlementReconciliationService;
import com.kaiyun.modules.cases.service.SettlementReconciliationService.Reconciliation;
import com.kaiyun.modules.cases.vo.SettlementRow;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;

import static com.kaiyun.modules.auth.service.AdminFeature.CASE_SETTLEMENT_EXPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.CASE_SETTLEMENT_RECONCILE;

@RestController
@RequestMapping("/api/service-record/settlement")
public class SettlementExportController {
    private final SettlementExportService settlements;
    private final SettlementReconciliationService reconciliation;
    private final AdminPermissionService permissions;

    public SettlementExportController(SettlementExportService settlements, SettlementReconciliationService reconciliation,
            AdminPermissionService permissions) {
        this.settlements = settlements;
        this.reconciliation = reconciliation;
        this.permissions = permissions;
    }

    /** 返回结算导出的保险公司与项目筛选选项，包括可查询历史赔付的项目。 */
    @GetMapping("/options")
    public Result<List<ProjectOption>> options(HttpServletRequest request) {
        permissions.requireAnyFeature(request, CASE_SETTLEMENT_EXPORT, CASE_SETTLEMENT_RECONCILE);
        return Result.success(settlements.options());
    }

    /** 分页查询所选赔付确认日期范围内可用于核对的系统账单明细。 */
    @GetMapping("/cases")
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    public Result<AdminListPage<SettlementRow>> cases(SettlementQuery query) {
        return Result.success(settlements.page(query));
    }

    /**
     * 生成所选赔付确认时间段内的 Excel 账单，包含汇总与全部匹配明细。
     *
     * @param query 起止日期均包含当天，可按保险公司和项目筛选
     * @param request 管理端鉴权及导出审计上下文
     * @return 供浏览器下载的 Excel 文件
     */
    @GetMapping("/export")
    @RequiresFeature(CASE_SETTLEMENT_EXPORT)
    @Audited(AuditAction.CASE_SETTLEMENT_EXPORT)
    public ResponseEntity<byte[]> export(SettlementQuery query, HttpServletRequest request) throws IOException {
        SettlementExportService.Export export = settlements.export(query);
        PlatformOperationLog.result(request, "赔付结算/" + query.getFrom() + "/" + query.getTo(), null, null);
        PlatformOperationLog.details(request, "导出明细 " + export.getRowCount() + " 笔");
        String filename = "settlement-" + query.getFrom() + "_" + query.getTo() + ".xlsx";
        return ExcelDownload.attachment(filename, export.getContent());
    }

    /** 对比上传的合作方明细和同范围的系统账单，返回汇总与逐笔差异。 */
    @PostMapping("/reconcile")
    @RequiresFeature(CASE_SETTLEMENT_RECONCILE)
    @Audited(AuditAction.CASE_SETTLEMENT_RECONCILE)
    public Result<Reconciliation> reconcile(SettlementQuery query, @RequestParam MultipartFile file,
            HttpServletRequest request) throws IOException {
        Reconciliation result = reconciliation.reconcile(query, file);
        PlatformOperationLog.result(request, "赔付结算/" + query.getFrom() + "/" + query.getTo(), null, null);
        PlatformOperationLog.details(request, "系统 " + result.getSystemCount() + " 笔，合作方 " + result.getPartnerCount()
                + " 笔，差异 " + result.getDifferences().size() + " 笔");
        return Result.success(result);
    }
}
