package com.yidian.easypoints.common.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

// 访问日志拦截器（对齐 BZ-Hospital AccessLogInterceptor）：每个请求完成输出一行
// "请求完成: {方法} {路径} status={状态} 耗时ms={} userId={}"——接口耗时/慢查询排查入口。
// 最先注册（先于鉴权拦截器）：鉴权拒绝（401/403）路径 preHandle 返回 false 后
// afterCompletion 仍会触发，被拒请求同样有访问日志。
// userId 取 MDC（鉴权拦截器身份解析成功后写入 employee:N/admin:N；未登录/被拒请求为 "-"）。
@Component
public class AccessLogInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AccessLogInterceptor.class);

    // 计时起点的 request attribute key
    private static final String ATTR_START_NANO = "easypoints.accessLogStartNano";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // CORS 预检不产生业务访问日志
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        request.setAttribute(ATTR_START_NANO, System.nanoTime());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        Object start = request.getAttribute(ATTR_START_NANO);
        if (start == null) {
            // OPTIONS 预检未记起点，跳过
            return;
        }
        long costMs = (System.nanoTime() - (Long) start) / 1_000_000;
        String userId = MDC.get("userId");
        log.info("请求完成: {} {} status={} 耗时ms={} userId={}",
                request.getMethod(), request.getRequestURI(), response.getStatus(), costMs,
                userId == null ? "-" : userId);
    }
}
