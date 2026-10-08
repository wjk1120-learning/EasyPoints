package com.yidian.easypoints.common.exception;

import lombok.Getter;

// 业务失败统一异常：携带 HTTP 状态码与对用户的错误文案，由 GlobalExceptionHandler 统一转响应
// 三层失败语义：未登录/令牌失效=拦截器 401；权限不足=403；业务失败=本异常
@Getter
public class BusinessException extends RuntimeException {

    // 对外的 HTTP 状态码（400/403/404/413...）
    private final int httpStatus;

    public BusinessException(int httpStatus, String msg) {
        super(msg);
        this.httpStatus = httpStatus;
    }

    // 参数/业务校验失败（400）
    public static BusinessException badRequest(String msg) {
        return new BusinessException(400, msg);
    }

    // 越权（403）
    public static BusinessException forbidden(String msg) {
        return new BusinessException(403, msg);
    }

    // 资源不存在（404）
    public static BusinessException notFound(String msg) {
        return new BusinessException(404, msg);
    }

    // 上传文件过大（413）
    public static BusinessException tooLarge(String msg) {
        return new BusinessException(413, msg);
    }

    // 服务器错误（500）
    public static BusinessException internal(String msg) {
        return new BusinessException(500, msg);
    }
}
