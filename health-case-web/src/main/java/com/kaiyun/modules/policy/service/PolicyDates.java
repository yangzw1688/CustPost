package com.kaiyun.modules.policy.service;

import java.time.LocalDate;

/** 保单导入、入站和变更共用的保障日期约束。 */
final class PolicyDates {
    private PolicyDates() { }

    /** 单个非空保障日期须落在数据库支持的年份范围内。 */
    static boolean isOutsideStorageRange(LocalDate date) {
        return date != null && (date.getYear() < 1000 || date.getYear() > 9999);
    }

    /** 起止日期均允许省略，同一天可作为完整保障区间。 */
    static boolean isInvalidPeriod(LocalDate start, LocalDate end) {
        return isOutsideStorageRange(start) || isOutsideStorageRange(end)
                || start != null && end != null && end.isBefore(start);
    }
}
