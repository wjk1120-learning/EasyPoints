package com.yidian.easypoints.common.util;

import jakarta.servlet.http.HttpServletRequest;

// Servlet 请求工具：客户端 IP 提取等
// 工具类禁止实例化
public final class ServletUtil {

    private ServletUtil() {}

    // 客户端 IP：优先取 X-Forwarded-For 首段（Nginx 同域代理场景），否则取直连地址
    public static String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
