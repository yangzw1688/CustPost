package com.kaiyun.modules.cases.service;

import com.kaiyun.modules.auth.service.DataScope;
import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.modules.cases.dto.SettlementQuery;
import com.kaiyun.modules.cases.mapper.ServiceRecordMapper;
import com.kaiyun.modules.cases.vo.SettlementRow;
import com.kaiyun.modules.cases.vo.SettlementBatch;
import lombok.Value;
import org.apache.ibatis.cursor.Cursor;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class SettlementExportService {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    static final String CASE_ID_HEADER = "案件编号";
    static final String PAYOUT_HEADER = "赔付金额（元）";
    private final ServiceRecordMapper records;
    private final JdbcTemplate jdbc;

    public SettlementExportService(ServiceRecordMapper records, JdbcTemplate jdbc) {
        this.records = records;
        this.jdbc = jdbc;
    }

    /** 列出可用于历史账单筛选的保险公司与项目，包含无项目的保险公司。 */
    public List<ProjectOption> options() {
        return jdbc.query("SELECT c.id,c.name,p.id,p.name FROM insurance_company c"
                        + " LEFT JOIN service_project p ON p.insurer_id=c.id WHERE " + DataScope.current().companies("c.id")
                        + " OR " + DataScope.current().projects("p.id") + " ORDER BY c.name,c.id,p.name,p.id",
                (row, index) -> new ProjectOption(row.getLong(1), row.getString(2), row.getObject(3, Long.class), row.getString(4)));
    }

    /** 按导出与对账共用的口径查询已确认赔付案件，并返回分页总数。 */
    @Transactional(readOnly = true)
    public AdminListPage<SettlementRow> page(SettlementQuery query) {
        query.validate();
        long total = records.countSettlementRows(query);
        int page = query.pageWithin(total);
        return new AdminListPage<>(page, total, records.selectSettlementPage(query, query.offset(page)));
    }

    /**
     * 按包含起止日的确认日期区间导出全部匹配赔付记录，逐笔累加求得汇总金额。
     *
     * @param query 日期区间及可选公司、项目筛选
     * @return Excel 内容及实际导出的明细数量
     * @throws java.io.IOException 读取明细游标或生成工作簿失败时抛出
     */
    @Transactional(readOnly = true)
    public Export export(SettlementQuery query) throws IOException {
        query.validate();
        try (Cursor<SettlementRow> rows = records.selectSettlementRows(query)) {
            return write(query, rows, null);
        }
    }

    /** 实时导出与历史批次共用相同的列、金额精度及汇总口径。 */
    Export write(SettlementQuery query, Iterable<SettlementRow> rows, String batchNo) throws IOException {
        LocalDate from = query.getFrom();
        LocalDate to = query.getTo();

        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            workbook.setCompressTempFiles(true);
            CellStyle money = workbook.createCellStyle();
            money.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
            Sheet summary = workbook.createSheet("汇总");
            summary.setColumnWidth(0, 25 * 256);
            summary.setColumnWidth(1, 30 * 256);
            Sheet detail = newDetailSheet(workbook);
            int detailRow = 1;
            long count = 0;
            BigDecimal total = BigDecimal.ZERO;
            for (SettlementRow item : rows) {
                if (detailRow == SpreadsheetVersion.EXCEL2007.getMaxRows()) {
                    detail = newDetailSheet(workbook);
                    detailRow = 1;
                }
                Row row = detail.createRow(detailRow++);
                row.createCell(0).setCellValue(item.getCaseId().toString());
                row.createCell(1).setCellValue(item.getPolicyNo());
                row.createCell(2).setCellValue(item.getInsurerCode());
                row.createCell(3).setCellValue(item.getInsurerName());
                row.createCell(4).setCellValue(item.getProjectCode());
                row.createCell(5).setCellValue(item.getProjectName());
                row.createCell(6).setCellValue(DATE_TIME.format(item.getPaymentConfirmedAt()));
                setAmount(row.createCell(7), item.getPayoutAmount(), money);
                total = total.add(item.getPayoutAmount());
                count++;
            }
            summaryText(summary, 0, "日期口径", "线下赔付确认时间");
            summaryText(summary, 1, "开始日期", from.toString());
            summaryText(summary, 2, "结束日期", to.toString());
            summaryText(summary, 3, "保险公司编号", query.getInsurerId() == null ? "全部" : query.getInsurerId().toString());
            summaryText(summary, 4, "项目编号", query.getProjectId() == null ? "全部" : query.getProjectId().toString());
            Row countRow = summary.createRow(5);
            countRow.createCell(0).setCellValue("明细笔数");
            countRow.createCell(1).setCellValue(count);
            Row totalRow = summary.createRow(6);
            totalRow.createCell(0).setCellValue("赔付金额合计（元）");
            setAmount(totalRow.createCell(1), total, money);
            if (batchNo != null) summaryText(summary, 7, "结算批次", batchNo);
            workbook.write(output);
            return new Export(output.toByteArray(), count);
        }
    }

    /** 导出当前核对轮次，保留空金额与零金额的区别。 */
    byte[] writeDifferences(SettlementBatch batch) throws IOException {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("差异明细");
            CellStyle money = workbook.createCellStyle();
            money.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
            String[] headers = {"批次号", CASE_ID_HEADER, "差异类型", "系统金额", "合作方金额", "处理备注", "处理人", "处理时间"};
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                sheet.setColumnWidth(i, (i == 0 || i == 5 ? 36 : 22) * 256);
                header.createCell(i).setCellValue(headers[i]);
            }
            int index = 1;
            for (SettlementBatch.Difference diff : batch.getDifferences()) {
                Row row = sheet.createRow(index++);
                row.createCell(0).setCellValue(batch.getBatchNo());
                row.createCell(1).setCellValue(diff.getCaseId());
                row.createCell(2).setCellValue("ONLY_SYSTEM".equals(diff.getDifferenceType()) ? "仅系统有记录"
                        : "ONLY_PARTNER".equals(diff.getDifferenceType()) ? "仅合作方有记录" : "金额不一致");
                if (diff.getSystemAmount() != null) setAmount(row.createCell(3), diff.getSystemAmount(), money);
                if (diff.getPartnerAmount() != null) setAmount(row.createCell(4), diff.getPartnerAmount(), money);
                row.createCell(5).setCellValue(diff.getResolution());
                row.createCell(6).setCellValue(diff.getResolvedBy());
                if (diff.getResolvedAt() != null) row.createCell(7).setCellValue(DATE_TIME.format(diff.getResolvedAt()));
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    /** 创建一张具有固定表头及列宽的结算明细工作表。 */
    private static Sheet newDetailSheet(SXSSFWorkbook workbook) {
        Sheet sheet = workbook.createSheet("明细 " + workbook.getNumberOfSheets());
        sheet.createFreezePane(0, 1);
        Row header = sheet.createRow(0);
        String[] columns = {CASE_ID_HEADER, "保单号", "保险公司编码", "保险公司", "项目编码", "项目", "赔付确认时间", PAYOUT_HEADER};
        for (int column = 0; column < columns.length; column++) {
            header.createCell(column).setCellValue(columns[column]);
            sheet.setColumnWidth(column, 24 * 256);
        }
        return sheet;
    }

    private static void summaryText(Sheet summary, int index, String label, String value) {
        Row row = summary.createRow(index);
        row.createCell(0).setCellValue(label);
        row.createCell(1).setCellValue(value);
    }

    /** 以两位小数展示常规金额，超出 Excel 数值精度的金额保留原始文本。 */
    private static void setAmount(Cell cell, BigDecimal value, CellStyle style) {
        if (value.precision() > 15) {
            cell.setCellValue(value.toPlainString());
        } else {
            cell.setCellValue(value.doubleValue());
            cell.setCellStyle(style);
        }
    }

    @Value
    public static class ProjectOption {
        long insurerId;
        String insurerName;
        Long projectId;
        String projectName;
    }

    @Value
    public static class Export {
        byte[] content;
        long rowCount;
    }
}
