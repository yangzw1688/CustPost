package com.kaiyun.modules.user.dto;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.pagination.AdminDateRangeQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class UserQuery extends AdminDateRangeQuery {
    private String phone = "";
    private String source = "";

    /** 规范化用户筛选条件，校验手机号片段、来源枚举和登录日期范围。 */
    public void validate() {
        phone = phone == null ? "" : phone.trim();
        source = source == null ? "" : source.trim();
        if (!phone.isEmpty() && !phone.matches("[0-9]{1,11}")) throw new BusinessException(400, "手机号筛选请输入1至11位数字");
        if (!source.isEmpty() && !"LOGIN".equals(source) && !"BUSINESS".equals(source)) {
            throw new BusinessException(400, "请选择有效的用户来源");
        }
        if (hasReversedDateRange()) throw new BusinessException(400, "结束日期不能早于开始日期");
        LocalDate from = getFrom();
        LocalDate to = getTo();
        if ((from != null && from.getYear() < 1000) || (to != null && (to.getYear() < 1000 || to.getYear() >= 9999))) {
            throw new BusinessException(400, "登录日期超出支持范围");
        }
    }
}
