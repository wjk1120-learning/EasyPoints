package com.yidian.easypoints.auth.interceptor;

import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import com.yidian.easypoints.auth.service.JwtService;
import com.yidian.easypoints.auth.service.RevocationService;
import com.yidian.easypoints.mapper.AdminDepartmentMapper;
import com.yidian.easypoints.mapper.AdminMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// 管理端鉴权拦截器单测：Redis 故障降级放行（fail-open）、黑名单/版本失效仍拒、正常路径放行
class AdminAuthInterceptorTest {

    private final JwtService jwtService = mock(JwtService.class);

    private final RevocationService revocationService = mock(RevocationService.class);

    private final AdminMapper adminMapper = mock(AdminMapper.class);

    private final AdminDepartmentMapper adminDepartmentMapper = mock(AdminDepartmentMapper.class);

    private final AdminAuthInterceptor interceptor = new AdminAuthInterceptor(jwtService,
            revocationService, adminMapper, adminDepartmentMapper, new ObjectMapper());

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer test-token");
        when(jwtService.parse("test-token", "admin")).thenReturn(
                new JwtService.ParsedToken(1L, "admin", "super_admin", "jti-1", 0L, null));
        when(adminMapper.selectById(1L)).thenReturn(admin());
        when(adminDepartmentMapper.selectDepartmentIdsByAdminId(1L)).thenReturn(List.of());
    }

    private static AdminEntity admin() {
        AdminEntity admin = new AdminEntity();
        admin.setId(1L);
        admin.setName("系统管理员");
        admin.setRole("super_admin");
        return admin;
    }

    @Test
    void degraded_redisDown_passesThrough() throws Exception {
        when(revocationService.checkAccess("jti-1", "admin", 1L, 0L))
                .thenReturn(new RevocationService.RevocationCheck(false, false, true));

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals(200, response.getStatus());
    }

    @Test
    void blacklisted_rejectsWith401() throws Exception {
        when(revocationService.checkAccess("jti-1", "admin", 1L, 0L))
                .thenReturn(new RevocationService.RevocationCheck(true, false, false));

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void staleVersion_rejectsWith401() throws Exception {
        when(revocationService.checkAccess("jti-1", "admin", 1L, 0L))
                .thenReturn(new RevocationService.RevocationCheck(false, true, false));

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void healthyCheck_passesThrough() throws Exception {
        when(revocationService.checkAccess("jti-1", "admin", 1L, 0L))
                .thenReturn(new RevocationService.RevocationCheck(false, false, false));

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals(200, response.getStatus());
    }

    @Test
    void adminDeleted_rejectsWith401_evenIfDegraded() throws Exception {
        // 降级放行不等于无兜底：账号已删（实时查库为空）仍 401
        when(revocationService.checkAccess(any(), any(), eq(1L), eq(0L)))
                .thenReturn(new RevocationService.RevocationCheck(false, false, true));
        when(adminMapper.selectById(1L)).thenReturn(null);

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }
}
