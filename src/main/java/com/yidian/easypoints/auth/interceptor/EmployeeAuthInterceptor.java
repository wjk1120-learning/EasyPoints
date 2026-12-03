package com.yidian.easypoints.auth.interceptor;

import tools.jackson.databind.ObjectMapper;
import com.yidian.easypoints.auth.filter.RequestTraceFilter;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.auth.service.JwtService;
import com.yidian.easypoints.auth.service.RevocationService;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.mapper.EmployeeMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

// 员工端鉴权拦截器：Bearer 解析 → typ/aud=employee 断言 → Redis 即时撤销校验（fail-open）→ 员工状态实时校验
// 拦截 /miniapp/**（排除 login/refresh）；员工 status 主键实时查询是 Redis 故障时的最后兜底
@Slf4j
@Component
@RequiredArgsConstructor
public class EmployeeAuthInterceptor implements HandlerInterceptor {

    // 当前身份的 request attribute key（参数解析器读取）
    public static final String ATTR_CURRENT_EMPLOYEE = "easypoints.currentEmployee";

    // dev 冒充过滤器注入的员工 ID key（仅 dev 注册）
    public static final String ATTR_DEV_EMPLOYEE_ID = "easypoints.devEmployeeId";

    private final JwtService jwtService;

    private final RevocationService revocationService;

    private final EmployeeMapper employeeMapper;

    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // CORS 预检不带 token，直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        // dev 冒充后门：跳过 JWT，直接按 DB 加载身份
        Long devEmployeeId = (Long) request.getAttribute(ATTR_DEV_EMPLOYEE_ID);
        if (devEmployeeId != null) {
            return handleAuthenticated(employeeMapper.selectById(devEmployeeId), request, response);
        }
        String token = AdminAuthInterceptor.bearerToken(request);
        if (token == null) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        JwtService.ParsedToken parsed = jwtService.parse(token, "employee");
        if (parsed == null) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        // 员工端 fail-open：Redis 故障放行并告警（员工状态实时校验仍在，兜底安全）
        RevocationService.RevocationCheck check =
                revocationService.checkAccess(parsed.jti(), "employee", parsed.subjectId(), parsed.ver());
        if (check.degraded()) {
            log.warn("Redis 不可用，员工端鉴权降级放行（在职状态实时校验兜底）");
        } else if (check.blacklisted() || check.staleVersion()) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        return handleAuthenticated(employeeMapper.selectById(parsed.subjectId()), request, response);
    }

    // 每请求实时校验员工在职状态（主键查询；离职/删除即拒）
    private boolean handleAuthenticated(EmployeeEntity employee, HttpServletRequest request,
                                        HttpServletResponse response) throws Exception {
        if (employee == null || !"active".equals(employee.getStatus())) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        // MDC 身份回填：后续业务日志自动带员工身份（RequestTraceFilter finally 清理）
        MDC.put(RequestTraceFilter.MDC_USER_ID, "employee:" + employee.getId());
        request.setAttribute(ATTR_CURRENT_EMPLOYEE, new EmployeeIdentity(employee.getId()));
        return true;
    }
}
