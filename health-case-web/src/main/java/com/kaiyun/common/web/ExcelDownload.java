package com.kaiyun.common.web;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** 生成管理端 Excel 导出接口共用的文件响应。 */
public final class ExcelDownload {
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private ExcelDownload() { }

    /** 为已生成的 Excel 内容设置下载文件名、类型和长度。 */
    public static ResponseEntity<byte[]> attachment(String filename, byte[] content) {
        return ResponseEntity.ok().contentType(XLSX).contentLength(content.length)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.builder("attachment").filename(filename).build().toString())
                .body(content);
    }
}
