package com.kaiyun.modules.cases.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 结算批次汇总。差异明细及操作历史仅在详情接口加载。 */
@Data
public class SettlementBatch {
    private String batchNo;
    private Long insurerId;
    private String insurerName;
    private Long projectId;
    private String projectName;
    private LocalDate dateFrom;
    private LocalDate dateTo;
    private int systemCount;
    private BigDecimal systemTotal;
    private Integer partnerCount;
    private BigDecimal partnerTotal;
    private Integer matchedCount;
    private int differenceCount;
    private int pendingCount;
    private int roundNo;
    private int revision;
    private String status;
    private String createdBy;
    private LocalDateTime createdAt;
    private List<Difference> differences;
    private List<Event> events;

    @Data
    public static class Difference {
        private String caseId;
        private String differenceType;
        private BigDecimal systemAmount;
        private BigDecimal partnerAmount;
        private String resolution;
        private String resolvedBy;
        private LocalDateTime resolvedAt;
    }

    @Data
    public static class Event {
        private String actionName;
        private String actor;
        private String remark;
        private LocalDateTime createdAt;
    }
}
