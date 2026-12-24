package com.kaiyun.common.exception;

import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import javax.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** 将业务异常转换为约定的 HTTP 状态和响应体，并为启用审计的请求附加失败摘要。 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> business(BusinessException exception, HttpServletRequest request) {
        // 只记录已允许返回给页面的业务提示，不保存异常堆栈或请求参数。
        PlatformOperationLog.failure(request, exception.getMessage());
        return error(exception.getStatus(), exception.getMessage());
    }

    /** 将数据库唯一键冲突统一返回为 HTTP 409。 */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> duplicate(DuplicateKeyException exception) {
        return error(409, "配置标识已存在，请使用其他标识");
    }

    /** 将请求体解析、参数绑定和类型转换错误统一返回为 HTTP 400。 */
    @ExceptionHandler({BindException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Result<Void>> invalidParameters(Exception exception) {
        return error(400, "请求参数不正确，请检查后重试");
    }

    /** 对超过上传请求限制的文件返回 HTTP 413。 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Result<Void>> uploadTooLarge(MaxUploadSizeExceededException exception) {
        return error(413, "上传文件过大，单个文件不能超过10MB，整次上传不能超过100MB");
    }

    /** 对损坏或不完整的 multipart 请求返回可重试的参数错误。 */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Result<Void>> invalidUpload(MultipartException exception) {
        return error(400, "上传内容不完整，请重新选择附件后提交");
    }

    /** 对路由不支持的 HTTP 方法返回 HTTP 405。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> unsupportedMethod(HttpRequestMethodNotSupportedException exception) {
        return error(405, "请求方式不支持");
    }

    /** 对路由不支持的请求类型返回 HTTP 415。 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Result<Void>> unsupportedContentType(HttpMediaTypeNotSupportedException exception) {
        return error(415, "请求内容类型不支持");
    }

    /** 数据库异常消息可能包含原始 SQL 和用户输入，具体错误码见同线程的 [DB] 日志。 */
    @ExceptionHandler({DataAccessException.class, TransactionException.class, java.sql.SQLException.class})
    public ResponseEntity<Result<Void>> database(Exception exception) {
        log.error("API 数据库操作失败，异常类型={}", exception.getClass().getSimpleName());
        return error(500, "服务暂时不可用，请稍后重试");
    }

    /** 记录未预期的异常细节，并向客户端返回统一的 HTTP 500 提示。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> unexpected(Exception exception) {
        // 详细异常仅写入日志，避免向页面泄露 SQL、内部路径或连接信息。
        log.error("API 请求处理失败", exception);
        return error(500, "服务暂时不可用，请稍后重试");
    }

    private ResponseEntity<Result<Void>> error(int status, String message) {
        return ResponseEntity.status(status).body(Result.error(status, message));
    }
}
