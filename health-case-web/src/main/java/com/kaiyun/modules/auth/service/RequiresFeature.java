package com.kaiyun.modules.auth.service;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresFeature {
    /** 指定访问当前管理端接口所需的功能权限。 */
    AdminFeature[] value();
}
