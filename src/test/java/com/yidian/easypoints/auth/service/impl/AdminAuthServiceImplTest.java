package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.pojo.dto.AdminLoginDto;
import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import com.yidian.easypoints.auth.pojo.vo.AdminLoginVo;
import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;
import com.yidian.easypoints.auth.service.LoginGuardService;
import com.yidian.easypoints.auth.service.RefreshTokenService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.mapper.AdminDepartmentMapper;
import com.yidian.easypoints.mapper.AdminMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 管理端登录单测：锁定/未知账号/密码错误同文案不泄露、失败计数只记密码错误、成功清零并签发
class AdminAuthServiceImplTest {

    private static final String MSG = "账号或密码错误";

    private final AdminMapper adminMapper = mock(AdminMapper.class);

    private final AdminDepartmentMapper adminDepartmentMapper = mock(AdminDepartmentMapper.class);

    private final LoginGuardService loginGuardService = mock(LoginGuardService.class);

    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);

    private final AdminAuthServiceImpl service =
            new AdminAuthServiceImpl(adminMapper, adminDepartmentMapper, loginGuardService, refreshTokenService);

    private static AdminEntity admin(String passwordHash) {
        AdminEntity admin = new AdminEntity();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setPasswordHash(passwordHash);
        admin.setName("系统管理员");
        admin.setRole("super_admin");
        return admin;
    }

    private static AdminLoginDto dto(String username, String password) {
        AdminLoginDto dto = new AdminLoginDto();
        dto.setUsername(username);
        dto.setPassword(password);
        return dto;
    }

    @Test
    void login_locked_sameMessage_withoutLookupOrToken() {
        when(loginGuardService.isLocked("admin", "1.2.3.4")).thenReturn(true);
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.login(dto("admin", "admin123"), "1.2.3.4"));
        assertEquals(401, e.getHttpStatus());
        assertEquals(MSG, e.getMessage());
        verify(adminMapper, never()).selectByUsername(anyString());
        verify(refreshTokenService, never()).issueForLogin(anyString(), anyLong(), anyString(), anyString());
    }

    @Test
    void login_unknownUser_sameMessage_withoutFailureCount() {
        when(adminMapper.selectByUsername("ghost")).thenReturn(null);
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.login(dto("ghost", "whatever"), "1.2.3.4"));
        assertEquals(401, e.getHttpStatus());
        assertEquals(MSG, e.getMessage());
        verify(loginGuardService, never()).recordFailure(anyString(), anyString());
    }

    @Test
    void login_wrongPassword_recordsFailure_andDoesNotIssue() {
        String hash = new BCryptPasswordEncoder().encode("correct-password");
        when(adminMapper.selectByUsername("admin")).thenReturn(admin(hash));
        BusinessException e = assertThrows(BusinessException.class,
                () -> service.login(dto("admin", "wrong"), "1.2.3.4"));
        assertEquals(401, e.getHttpStatus());
        assertEquals(MSG, e.getMessage());
        verify(loginGuardService).recordFailure("admin", "1.2.3.4");
        verify(refreshTokenService, never()).issueForLogin(anyString(), anyLong(), anyString(), anyString());
    }

    @Test
    void login_success_clearsGuard_andIssuesPair() {
        String hash = new BCryptPasswordEncoder().encode("admin123");
        when(adminMapper.selectByUsername("admin")).thenReturn(admin(hash));
        when(refreshTokenService.issueForLogin(eq("admin"), eq(1L), eq("super_admin"), eq("1.2.3.4")))
                .thenReturn(TokenPairVo.of("access", "refresh", 7200L));
        when(adminDepartmentMapper.selectDepartmentIdsByAdminId(1L)).thenReturn(List.of(1L, 2L));

        AdminLoginVo vo = service.login(dto("admin", "admin123"), "1.2.3.4");

        assertNotNull(vo);
        assertEquals("access", vo.getAccessToken());
        verify(loginGuardService).clear("admin", "1.2.3.4");
        verify(loginGuardService, never()).recordFailure(any(), any());
    }
}
