package com.kaiyun.modules.auth.service;

public interface LoginSmsSender {
    /** 检查短信供应商及模板配置，可在占用发送额度前调用。 */
    void checkConfiguration();

    /** 使用供应商模板向指定手机号提交登录验证码。供应商拒绝时抛出业务异常。 */
    void send(String phone, String code);
}
