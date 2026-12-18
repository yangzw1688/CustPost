package com.kaiyun.modules.platform.dto;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.common.pagination.AdminDateRangeQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import java.time.LocalDate;
import java.util.Arrays;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class OperationLogQuery extends AdminDateRangeQuery {
    private String module = "";
    private String action = "";
    private String operator = "";
    private String target = "";
    private String result = "";

    /** 规范化审计筛选条件，遮盖手机号并校验动作、结果和日期范围。 */
    public void validate() {
        module = text(module, 32);
        action = text(action, 64);
        operator = text(operator, 32).replaceFirst("^(\\d{3})\\d{4}(\\d{4})$", "$1****$2");
        target = text(target, 160).replaceAll("(?<!\\d)(\\d{3})\\d{4}(\\d{4})(?!\\d)", "$1****$2");
        result = text(result, 16);
        if (!module.isEmpty() && Arrays.stream(AuditAction.values()).noneMatch(value -> value.getModule().equals(module))) {
            throw invalid("请选择有效的操作模块");
        }
        if (!action.isEmpty() && Arrays.stream(AuditAction.values()).noneMatch(value -> value.name().equals(action))) {
            throw invalid("请选择有效的操作类型");
        }
        if (!result.isEmpty() && !"SUCCESS".equals(result) && !"FAILURE".equals(result)) throw invalid("请选择有效的操作结果");
        if (hasReversedDateRange()) throw invalid("结束日期不能早于开始日期");
        LocalDate to = getTo();
        if (to != null && to.getYear() >= 9999) throw invalid("结束日期超出支持范围");
    }

    private static String text(String value, int max) {
        String result = value == null ? "" : value.trim();
        if (result.length() > max) throw invalid("查询条件过长");
        return result;
    }

    private static BusinessException invalid(String message) { return new BusinessException(400, message); }
}
