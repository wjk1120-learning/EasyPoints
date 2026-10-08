package com.yidian.easypoints.auth.filter;

import com.yidian.easypoints.auth.interceptor.AdminAuthInterceptor;
import com.yidian.easypoints.auth.interceptor.EmployeeAuthInterceptor;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// dev 专属冒充过滤器（等价存量 header 后门的调试便利，prod 类路径不注册）
// 映射：x-admin-id: admin-root→1, admin-rd→2, 数字→该值, 其它→1；x-employee-id: emp-001→1, emp-002→2, 数字→该值, 其它→1
// 仅设置 dev 身份属性，拦截器据此跳过 JWT 校验；无 Authorization 时才可冒充（不影响真实登录调试）
public class DevHeaderIdentityFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        // 已携带真实令牌时不冒充，保证双令牌链路可在 dev 下完整调试
        if (request.getHeader("Authorization") == null) {
            String uri = request.getRequestURI();
            if (uri.startsWith("/admin/")) {
                String header = request.getHeader("x-admin-id");
                if (header != null && !header.isBlank()) {
                    request.setAttribute(AdminAuthInterceptor.ATTR_DEV_ADMIN_ID, mapAdminId(header.trim()));
                }
            } else if (uri.startsWith("/miniapp/")) {
                String header = request.getHeader("x-employee-id");
                if (header != null && !header.isBlank()) {
                    request.setAttribute(EmployeeAuthInterceptor.ATTR_DEV_EMPLOYEE_ID, mapEmployeeId(header.trim()));
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    // 管理端冒充映射（admin-root=种子超管1 / admin-rd=种子部门管理员2）
    private Long mapAdminId(String value) {
        return switch (value) {
            case "admin-root" -> 1L;
            case "admin-rd" -> 2L;
            default -> parseOrDefault(value, 1L);
        };
    }

    // 员工端冒充映射（emp-001/emp-002 对应种子员工 1/2）
    private Long mapEmployeeId(String value) {
        return switch (value) {
            case "emp-001" -> 1L;
            case "emp-002" -> 2L;
            default -> parseOrDefault(value, 1L);
        };
    }

    // 数字直传，其余回落默认身份（沿用存量后门语义）
    private Long parseOrDefault(String value, long defaultValue) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
