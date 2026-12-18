package com.kaiyun.modules.ui.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kaiyun.modules.ui.dto.UiPageDocument;

/** 页面读取与发布引用检查共用的配置解码。 */
final class UiPageDocumentCodec {
    private UiPageDocumentCodec() { }

    /** 解码数据库中的页面配置，并保留调用场景对应的出错提示。 */
    static UiPageDocument read(ObjectMapper json, String value, String errorMessage) {
        try {
            return json.readValue(value, UiPageDocument.class);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException(errorMessage, error);
        }
    }
}
