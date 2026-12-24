package com.kaiyun.modules.cases.service;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.web.ExcelWorkbookReader;
import com.kaiyun.modules.cases.dto.SettlementQuery;
import com.kaiyun.modules.cases.mapper.ServiceRecordMapper;
import com.kaiyun.modules.cases.vo.SettlementRow;
import lombok.Value;
import org.apache.ibatis.cursor.Cursor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.kaiyun.modules.cases.service.SettlementExportService.CASE_ID_HEADER;
import static com.kaiyun.modules.cases.service.SettlementExportService.PAYOUT_HEADER;

@Service
public class SettlementReconciliationService {
    static final int MAX_ROWS = 10_000;
    private static final Pattern CASE_ID = Pattern.compile("[1-9][0-9]{0,18}");
    private static final Pattern AMOUNT = Pattern.compile("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\\.[0-9]{1,2})?");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");

    private final ServiceRecordMapper records;

    public SettlementReconciliationService(ServiceRecordMapper records) {
        this.records = records;
    }

    /** 按案件编号和金额逐笔比较合作方明细与所选范围的系统已赔付账单。 */
    @Transactional(readOnly = true)
    public Reconciliation reconcile(SettlementQuery query, MultipartFile file) throws IOException {
        query.validate();
        try (Cursor<SettlementRow> rows = records.selectSettlementRows(query)) {
            return compare(rows, file);
        }
    }

    /** 批次只核对创建时留存的系统明细，避免重新查询产生金额漂移。 */
    Reconciliation compare(Iterable<SettlementRow> rows, MultipartFile file) throws IOException {
        Map<String, BigDecimal> partner = ExcelWorkbookReader.read(file, SettlementReconciliationService::readAmounts);
        BigDecimal partnerTotal = partner.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        int partnerCount = partner.size();
        BigDecimal systemTotal = BigDecimal.ZERO;
        int systemCount = 0;
        int matched = 0;
        List<Difference> differences = new ArrayList<>();
        for (SettlementRow row : rows) {
            if (++systemCount > MAX_ROWS) {
                throw new BusinessException(400, "系统账单超过 10000 笔，请缩小日期或项目范围");
            }
            String caseId = row.getCaseId().toString();
            BigDecimal system = row.getPayoutAmount();
            systemTotal = systemTotal.add(system);
            BigDecimal other = partner.remove(caseId);
            if (other == null) differences.add(new Difference(caseId, system, null, DifferenceType.ONLY_SYSTEM));
            else if (system.compareTo(other) != 0) {
                differences.add(new Difference(caseId, system, other, DifferenceType.AMOUNT_MISMATCH));
            } else {
                matched++;
            }
        }
        partner.forEach((id, amount) -> differences.add(new Difference(id, null, amount, DifferenceType.ONLY_PARTNER)));
        return new Reconciliation(systemCount, partnerCount, matched, systemTotal, partnerTotal, differences);
    }

    /** 读取首行列名匹配的明细工作表，同时支持系统导出账单中的多张明细表。 */
    private static Map<String, BigDecimal> readAmounts(Workbook workbook) {
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        boolean hasDetails = false;
        for (Sheet sheet : workbook) {
            if ("汇总".equals(sheet.getSheetName()) || sheet.getPhysicalNumberOfRows() == 0) continue;
            int idColumn = findColumn(sheet, CASE_ID_HEADER, "报案编号");
            int amountColumn = findColumn(sheet, PAYOUT_HEADER, "赔付金额");
            hasDetails = true;
            for (Row row : sheet) {
                if (row.getRowNum() == 0) continue;
                Cell idCell = row.getCell(idColumn);
                String id = cellText(idCell, row);
                String amount = cellText(row.getCell(amountColumn), row);
                if (id.isEmpty() && amount.isEmpty()) continue;
                if (!CASE_ID.matcher(id).matches() || id.length() == 19 && id.compareTo(Long.toString(Long.MAX_VALUE)) > 0) {
                    throw rowError(row, "案件编号须为有效正整数");
                }
                if (idCell.getCellType() == CellType.NUMERIC && id.length() > 15) {
                    throw rowError(row, "超过 15 位的案件编号请使用文本格式");
                }
                if (!AMOUNT.matcher(amount).matches()) throw rowError(row, "赔付金额须为非负数，最多两位小数");
                BigDecimal value = new BigDecimal(amount.replace(",", ""));
                if (value.compareTo(MAX_AMOUNT) > 0) throw rowError(row, "赔付金额超出支持范围");
                if (amounts.putIfAbsent(id, value) != null) throw rowError(row, "案件编号重复");
                if (amounts.size() > MAX_ROWS) throw rowError(row, "合作方账单最多支持 10000 笔");
            }
        }
        if (!hasDetails) throw new BusinessException(400, "账单须包含明细工作表");
        return amounts;
    }

    private static int findColumn(Sheet sheet, String label, String alias) {
        Row header = sheet.getRow(0);
        int index = -1;
        if (header != null) {
            for (Cell cell : header) {
                if (cell.getCellType() != CellType.STRING) continue;
                String title = cell.getStringCellValue().replaceAll("\\s+", "").replace('(', '（').replace(')', '）');
                if (!label.equals(title) && !alias.equals(title)) continue;
                if (index != -1) throw rowError(header, "表头重复：" + label);
                index = cell.getColumnIndex();
            }
        }
        if (index == -1) throw new BusinessException(400, "工作表「" + sheet.getSheetName() + "」首行缺少“" + label + "”列");
        return index;
    }

    private static String cellText(Cell cell, Row row) {
        if (cell == null || cell.getCellType() == CellType.BLANK) return "";
        if (cell.getCellType() == CellType.STRING) return cell.getStringCellValue().trim();
        if (cell.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
            return NumberToTextConverter.toText(cell.getNumericCellValue());
        }
        throw rowError(row, "案件编号和金额请使用文本或数字");
    }

    private static BusinessException rowError(Row row, String message) {
        return new BusinessException(400, "工作表「" + row.getSheet().getSheetName() + "」第 "
                + (row.getRowNum() + 1) + " 行：" + message);
    }

    public enum DifferenceType { ONLY_SYSTEM, ONLY_PARTNER, AMOUNT_MISMATCH }

    @Value
    public static class Difference {
        String caseId;
        BigDecimal systemAmount;
        BigDecimal partnerAmount;
        DifferenceType type;
    }

    @Value
    public static class Reconciliation {
        int systemCount;
        int partnerCount;
        int matchedCount;
        BigDecimal systemTotal;
        BigDecimal partnerTotal;
        List<Difference> differences;
    }
}
