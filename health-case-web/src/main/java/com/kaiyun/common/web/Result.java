package com.kaiyun.common.web;

import lombok.Data;

@Data
public class Result<T> {

    private Integer code;

    private String message;

    private T data;

    /** 构造包含业务数据的成功响应。 */
    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMessage("操作成功");
        result.setData(data);
        return result;
    }

    /** 构造无业务数据的成功响应，供写入、删除等操作返回。 */
    public static <T> Result<T> success() {
        return success(null);
    }

    /** 使用默认错误码构造失败响应。 */
    public static <T> Result<T> error(String message) {
        return error(500, message);
    }

    /** 按指定业务错误码与消息构造失败响应。 */
    public static <T> Result<T> error(int code, String message) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMessage(message);
        return result;
    }
}
