package com.kaiyun.modules.cases.vo;

import lombok.Value;
import java.time.LocalDateTime;

/** 仅供管理端查看的案件流转条目。 */
@Value
public class CaseEvent {
    long id;
    String type;
    String previousStatus;
    String nextStatus;
    String actor;
    String remark;
    LocalDateTime createdAt;
}
