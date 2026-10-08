package com.yidian.easypoints.auth.interceptor;

import tools.jackson.databind.ObjectMapper;
import com.yidian.easypoints.auth.annotation.RequireContentAdmin;
import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.JwtService;
import com.yidian.easypoints.auth.service.RevocationService;
import com.yidian.easypoints.mapper.AdminDepartmentMapper;
import com.yidian.easypoints.mapper.AdminMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

// 管理端鉴权拦截器：Bearer 解析 → typ/aud=admin 断言 → Redis 即时撤销校验（fail-closed）→ 身份注入
// 拦截 /admin/**（排除 login/refresh）；OPTIONS 预检直接放行（不带 token）
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAuthInterceptor implements HandlerInterceptor {

    // 当前身份的 request attribute key（参数解析器读取）
    public static final String ATTR_CURRENT_ADMIN = "easypoints.currentAdmin";

    // dev 冒充过滤器注入的管理员 ID key（仅 dev 注册，prod 类路径不加载）
    public static final String ATTR_DEV_ADMIN_ID = "easypoints.devAdminId";

    private final JwtService jwtService;

    private final RevocationService revocationService;

    private final AdminMapper adminMapper;

    private final AdminDepartmentMapper adminDepartmentMapper;

    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // CORS 预检不带 token，直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        // dev 冒充后门（等价存量调试便利）：跳过 JWT，直接按 DB 加载身份
        Long devAdminId = (Long) request.getAttribute(ATTR_DEV_ADMIN_ID);
        if (devAdminId != null) {
            return handleAuthenticated(adminMapper.selectById(devAdminId), request, response, handler);
        }
        String token = bearerToken(request);
        if (token == null) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        JwtService.ParsedToken parsed = jwtService.parse(token, "admin");
        if (parsed == null) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        // 一次 MGET 完成黑名单 + 版本号校验；管理端 fail-closed（防已作废令牌在故障窗口恢复管理权限）
        RevocationService.RevocationCheck check =
                revocationService.checkAccess(parsed.jti(), "admin", parsed.subjectId(), parsed.ver());
        if (check.degraded()) {
            AuthResponseWriter.write(response, 401, "登录状态校验失败，请稍后重试", objectMapper);
            return false;
        }
        if (check.blacklisted() || check.staleVersion()) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        return handleAuthenticated(adminMapper.selectById(parsed.subjectId()), request, response, handler);
    }

    // 身份装载 + @RequireContentAdmin 校验（读 HandlerMethod 注解，不走 AOP）
    private boolean handleAuthenticated(AdminEntity admin, HttpServletRequest request,
                                        HttpServletResponse response, Object handler) throws Exception {
        if (admin == null) {
            AuthResponseWriter.write(response, 401, "未登录", objectMapper);
            return false;
        }
        AdminIdentity identity = new AdminIdentity(admin.getId(), admin.getName(), admin.getRole(),
                adminDepartmentMapper.selectDepartmentIdsByAdminId(admin.getId()));
        request.setAttribute(ATTR_CURRENT_ADMIN, identity);
        if (handler instanceof HandlerMethod handlerMethod) {
            RequireContentAdmin annotation = AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getMethod(), RequireContentAdmin.class);
            if (annotation == null) {
                annotation = AnnotatedElementUtils.findMergedAnnotation(
                        handlerMethod.getBeanType(), RequireContentAdmin.class);
            }
            if (annotation != null && !identity.isGlobal()) {
                AuthResponseWriter.write(response, 403, annotation.msg(), objectMapper);
                return false;
            }
        }
        return true;
    }

    // 提取 Bearer 令牌（非 Bearer 形式视为未携带）
    static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }
}
