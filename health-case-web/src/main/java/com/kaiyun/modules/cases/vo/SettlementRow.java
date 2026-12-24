package com.kaiyun.modules.cases.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SettlementRow {
    private Long caseId;
    private Long insurerId;
    private Long projectId;
    private String policyNo;
    private String insurerCode;
    private String insurerName;
    private String projectCode;
    private String projectName;
    private BigDecimal payoutAmount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paymentConfirmedAt;
}
