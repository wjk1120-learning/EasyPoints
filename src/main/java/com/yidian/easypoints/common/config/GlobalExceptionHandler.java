package com.yidian.easypoints.common.config;

import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.response.BaseResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

// 全局异常兜底：所有错误响应统一 BaseResult 包裹（v3.0 契约）
// 意外异常只记 e.getMessage() 与堆栈，不落请求原始内容
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 业务失败：按异常携带的状态码返回
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<BaseResult<Void>> handleBusiness(BusinessException e) {
        return ResponseEntity.status(e.getHttpStatus()).body(BaseResult.error(e.getMessage()));
    }

    // 未注册路径一律 404（v3.0 取消恒 405 兼容路由）
    @ExceptionHandler({NoResourceFoundException.class})
    public ResponseEntity<BaseResult<Void>> handleNoResource(NoResourceFoundException e) {
        return ResponseEntity.status(404).body(BaseResult.error("接口不存在"));
    }

    // 已注册路径但方法不匹配：视同"方法+路径组合未注册"，一律 404
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<BaseResult<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(404).body(BaseResult.error("接口不存在"));
    }

    // 上传文件超过大小上限（Spring multipart 层先于业务校验拦截）
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<BaseResult<Void>> handleMaxUpload(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(413).body(BaseResult.error("文件过大"));
    }

    // 上传接口 Content-Type 非 multipart/form-data
    @ExceptionHandler({HttpMediaTypeNotSupportedException.class, MissingServletRequestPartException.class})
    public ResponseEntity<BaseResult<Void>> handleMediaType(Exception e) {
        return ResponseEntity.status(400).body(BaseResult.error("请使用 multipart/form-data 上传"));
    }

    // 请求体不可读/参数类型不匹配/缺参：客户端格式错误
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<BaseResult<Void>> handleUnreadable(Exception e) {
        return ResponseEntity.status(400).body(BaseResult.error("参数格式不合法"));
    }

    // 意外异常统一 500，文案不外泄内部细节
    @ExceptionHandler(Exception.class)
    public ResponseEntity<BaseResult<Void>> handleUnexpected(Exception e) {
        log.error("服务器错误: {}", e.getMessage(), e);
        return ResponseEntity.status(500).body(BaseResult.error("服务器错误"));
    }
}
