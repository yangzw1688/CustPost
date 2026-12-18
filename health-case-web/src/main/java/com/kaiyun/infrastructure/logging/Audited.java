package com.kaiyun.infrastructure.logging;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 标记需要持久化的平台操作；普通查询与浏览器实时预览不生成操作记录。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {
    /** 指定由平台操作日志拦截器记录的审计动作。 */
    AuditAction value();
}
