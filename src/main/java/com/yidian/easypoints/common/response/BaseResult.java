package com.yidian.easypoints.common.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// 统一响应包裹（v3.0 契约冻结）：成功 code=1，业务失败 code=0
// 未认证 401 / 意外 500 也走本结构，由拦截器与全局异常处理器写出
@Data
@AllArgsConstructor
@NoArgsConstructor
public class BaseResult<T> {

    // 成功响应码
    private static final int CODE_SUCCESS = 1;

    // 失败响应码
    private static final int CODE_ERROR = 0;

    // 响应码，1表示成功，0表示失败
    private Integer code;

    // 响应信息（失败时为对用户的错误文案）
    private String msg;

    // 返回的数据（业务失败时无 data）
    private T data;

    // 增删改，成功响应
    public static <T> BaseResult<T> success() {
        return new BaseResult<>(CODE_SUCCESS, "成功", null);
    }

    // 查询，成功响应
    public static <T> BaseResult<T> success(T data) {
        return new BaseResult<>(CODE_SUCCESS, "成功", data);
    }

    // 失败响应（HTTP 状态码由全局异常处理器/拦截器决定）
    public static <T> BaseResult<T> error(String msg) {
        return new BaseResult<>(CODE_ERROR, msg, null);
    }
}
