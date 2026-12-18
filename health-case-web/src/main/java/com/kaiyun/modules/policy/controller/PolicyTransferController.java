package com.kaiyun.modules.policy.controller;

import com.kaiyun.common.web.ExcelDownload;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.policy.service.PolicyExportService;
import com.kaiyun.modules.policy.service.PolicyImportService;
import com.kaiyun.modules.project.service.ProjectService;
import com.kaiyun.modules.project.vo.ManagementViews.Project;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_EXPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_IMPORT;
import static com.kaiyun.modules.auth.service.AdminFeature.POLICY_PARTNER_EXPORT;

@RestController
@RequestMapping("/api/policy")
public class PolicyTransferController {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final AdminPermissionService permissions;
    private final PolicyImportService imports;
    private final PolicyExportService exports;
    private final ProjectService projects;

    public PolicyTransferController(AdminPermissionService permissions, PolicyImportService imports, PolicyExportService exports, ProjectService projects) {
        this.permissions = permissions;
        this.imports = imports;
        this.exports = exports;
        this.projects = projects;
    }

    /** 读取 Excel 的工作表、表头和字段匹配建议，供管理员建立导入映射。 */
    @PostMapping("/import/columns")
    @RequiresFeature(POLICY_IMPORT)
    public Result<PolicyImportService.Columns> columns(@RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "1") int sheetNumber, @RequestParam(defaultValue = "1") int headerRow,
            HttpServletRequest request) {

        return Result.success(imports.columns(file, sheetNumber, headerRow));
    }

    /** 按选定工作表、表头行和列映射预检导入文件，返回样例与行级错误。 */
    @PostMapping("/import/preview")
    @RequiresFeature(POLICY_IMPORT)
    public Result<PolicyImportService.Preview> preview(@RequestParam("file") MultipartFile file,
            @RequestParam int sheetNumber, @RequestParam int headerRow, @RequestParam String mapping,
            HttpServletRequest request) {

        return Result.success(imports.preview(file, sheetNumber, headerRow, mapping));
    }

    /**
     * 重新校验待导入文件并在事务内保存保单。可关联有效项目，返回实际写入数量。
     *
     * @param file 待导入的 Excel 文件
     * @param sheetNumber 从 1 开始的工作表编号
     * @param headerRow 从 1 开始的表头行号
     * @param mapping 业务字段到 Excel 列的映射
     * @param projectId 可选的归属项目编号
     * @param request 当前管理员会话与审计上下文
     * @return 保存成功的保单数量
     */
    @PostMapping("/import")
    @Audited(AuditAction.POLICY_IMPORT)
    @RequiresFeature(POLICY_IMPORT)
    public Result<Integer> save(@RequestParam("file") MultipartFile file,
            @RequestParam int sheetNumber, @RequestParam int headerRow, @RequestParam String mapping,
            @RequestParam(required = false) Long projectId,
            HttpServletRequest request) {
        String operator = permissions.requireAdmin(request).getPhone();
        int count = imports.save(file, sheetNumber, headerRow, mapping, operator, projectId);
        PlatformOperationLog.result(request, "保单批量导入", null, null);
        PlatformOperationLog.details(request, "成功导入 " + count + " 条保单");
        return Result.success(count);
    }

    /** 返回当前可接收保单导入的有效项目。 */
    @GetMapping("/project-options")
    @RequiresFeature(POLICY_IMPORT)
    public Result<List<Project>> projectOptions(HttpServletRequest request) {

        return Result.success(projects.options());
    }

    /** 列出可生成对外保单的运行中项目，便于按合作方隔离导出范围。 */
    @GetMapping("/partner-transfer/projects")
    @RequiresFeature(POLICY_PARTNER_EXPORT)
    public Result<List<Project>> partnerProjects() {
        return Result.success(projects.options());
    }

    /** 导出所选项目的保单交换文件，文件列包含业务编号、产品、状态和保障日期。 */
    @GetMapping("/partner-transfer/export")
    @Audited(AuditAction.POLICY_PARTNER_EXPORT)
    @RequiresFeature(POLICY_PARTNER_EXPORT)
    public ResponseEntity<byte[]> exportForPartner(@RequestParam long projectId,
            @RequestParam(defaultValue = "") String policyNo, HttpServletRequest request) throws IOException {
        Project project = projects.requireActive(projectId);
        byte[] file = exports.exportForPartner(project.getId(), project.getCode(), policyNo);
        PlatformOperationLog.result(request, "合作保单/项目 " + projectId, null, null);
        String filename = "partner-policies-" + FILE_TIME.format(LocalDateTime.now()) + ".xlsx";
        return ExcelDownload.attachment(filename, file);
    }

    /** 按保单号、被保人、状态和创建日期导出 Excel，并在服务端遮盖手机号和证件号。 */
    @GetMapping("/export")
    @Audited(AuditAction.POLICY_EXPORT)
    @RequiresFeature(POLICY_EXPORT)
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "") String policyNo, @RequestParam(defaultValue = "") String insuredName,
            @RequestParam(defaultValue = "") String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpServletRequest request) throws IOException {

        byte[] file = exports.export(policyNo, insuredName, status, from, to);
        PlatformOperationLog.result(request, "保单导出", null, null);
        PlatformOperationLog.details(request, "生成脱敏 Excel 文件，文件大小 " + file.length + " 字节");
        String filename = "policies-" + FILE_TIME.format(LocalDateTime.now()) + ".xlsx";
        return ExcelDownload.attachment(filename, file);
    }

}
