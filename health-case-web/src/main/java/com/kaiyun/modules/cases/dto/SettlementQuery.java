package com.kaiyun.modules.cases.dto;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.pagination.AdminListQuery;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class SettlementQuery extends AdminListQuery {
    private static final LocalDate MAX_DATE = LocalDate.of(9999, 12, 31);
    private Long insurerId;
    private Long projectId;

    /** 校验导出和对账共用的日期口径与可选项目范围。 */
    public void validate() {
        LocalDate from = getFrom();
        LocalDate to = getTo();
        if (from == null || to == null || from.getYear() < 1000 || to.getYear() > 9999 || hasReversedDateRange()) {
            throw new BusinessException(400, "请选择有效的赔付确认日期范围");
        }
        if ((insurerId != null && insurerId <= 0) || (projectId != null && projectId <= 0)) {
            throw new BusinessException(400, "保险公司或项目编号不正确");
        }
    }

    /** 用次日零点包含结束当天。结束日期为数据库日期上限时省略上界。 */
    @Override
    public LocalDateTime getUntilTime() {
        return MAX_DATE.equals(getTo()) ? null : super.getUntilTime();
    }
}
