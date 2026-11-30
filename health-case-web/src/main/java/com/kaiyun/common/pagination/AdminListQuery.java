package com.kaiyun.common.pagination;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AdminListQuery extends AdminPageQuery {
    private String name = "";
    private String phone = "";
    private String caseTitle = "";
    private String policyNo = "";
    private String insuredName = "";
    private String status = "";
    private boolean reviewPending;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    public LocalDateTime getFromTime() { return from == null ? null : from.atStartOfDay(); }
    public LocalDateTime getUntilTime() { return to == null ? null : to.plusDays(1).atStartOfDay(); }
}
