package com.kaiyun.common.validation;

import java.util.regex.Pattern;

/** 登录账号和业务归属共用的 11 位手机号规则。 */
public final class MobilePhone {
    public static final String REGEX = "^1[3-9][0-9]{9}$";
    private static final Pattern PATTERN = Pattern.compile(REGEX);

    private MobilePhone() { }

    /** 校验完整号码，空值及带有分隔符的值均不匹配。 */
    public static boolean isValid(String value) {
        return value != null && PATTERN.matcher(value).matches();
    }
}
