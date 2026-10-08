package com.yidian.easypoints.auth.interceptor;

import tools.jackson.databind.ObjectMapper;
import com.yidian.easypoints.common.response.BaseResult;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

// 拦截器手写错误响应：复用容器 ObjectMapper 序列化 BaseResult，显式 UTF-8
// 防 401 JSON 与全局响应格式漂移、中文 msg 乱码
// 工具类禁止实例化
public final class AuthResponseWriter {

    private AuthResponseWriter() {}

    // 写出 BaseResult.error 的 JSON 响应（status 由调用方给定）
    public static void write(HttpServletResponse response, int status, String msg, ObjectMapper objectMapper)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(BaseResult.error(msg)));
    }
}
