package com.kaiyun.common.pagination;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 管理端分页查询共用的日期条件，起止日期均包含当天。 */
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AdminDateRangeQuery extends AdminPageQuery {
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    /** 将开始日期转换为当天零点，作为查询的包含下界。 */
    public LocalDateTime getFromTime() {
        return from == null ? null : from.atStartOfDay();
    }

    /** 使用结束日期次日零点作为排他上界，包含结束当天的完整数据。 */
    public LocalDateTime getUntilTime() {
        return to == null ? null : to.plusDays(1).atStartOfDay();
    }

    /** 起止日期均已提供时，检查结束日期是否早于开始日期。 */
    public boolean hasReversedDateRange() {
        return from != null && to != null && to.isBefore(from);
    }
}
