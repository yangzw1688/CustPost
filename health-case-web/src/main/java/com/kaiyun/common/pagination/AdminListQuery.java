package com.kaiyun.common.pagination;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class AdminListQuery extends AdminDateRangeQuery {
    private String name = "";
    private String phone = "";
    private String caseTitle = "";
    private String policyNo = "";
    private String insuredName = "";
    private String status = "";
    private boolean reviewPending;
}
