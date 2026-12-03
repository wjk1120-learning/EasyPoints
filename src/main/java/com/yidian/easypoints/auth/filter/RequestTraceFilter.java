package com.yidian.easypoints.auth.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

// 请求链路追踪过滤器（全端注册，优先级最高——先于鉴权过滤器建立 MDC 上下文）：
// traceId：优先收 X-Request-Id（外部网关/负载均衡透传），缺失自动生成 UUID；
// userId：鉴权拦截器在身份解析成功后回填（employee:1 / admin:2），未登录请求留空。
// finally 中必须 clear——Tomcat 线程复用，残留 MDC 会把上一个请求的身份串到下一个请求日志里。
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {

    // MDC key（logback pattern 与 JSON 字段共用此命名）
    public static final String MDC_TRACE_ID = "traceId";

    public static final String MDC_USER_ID = "userId";

    // 后台定时任务的 MDC 标识 key（@Scheduled 入口绑定/finally 清理，JSON 顶层 task 字段）
    public static final String MDC_TASK = "task";

    // 网关透传请求 ID 的请求头名（缺省自动生成）
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String traceId = request.getHeader(REQUEST_ID_HEADER);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }
        MDC.put(MDC_TRACE_ID, traceId);
        // 响应头回带，前端/网关可对账单次请求
        response.setHeader(REQUEST_ID_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.clear();
        }
    }
}
