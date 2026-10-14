package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.pojo.dto.EmployeeLoginDto;
import com.yidian.easypoints.auth.pojo.vo.EmployeeLoginVo;
import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;
import com.yidian.easypoints.auth.service.RefreshTokenService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.WeComIdentityClient;
import com.yidian.easypoints.mapper.EmployeeMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 员工端登录单测：直登仅 dev profile（生产越权回归）、code 免登链路、同文案不泄露在职状态
class EmployeeAuthServiceImplTest {

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final WeComIdentityClient weComIdentityClient = mock(WeComIdentityClient.class);

    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);

    private static EmployeeEntity employee(long id, String status) {
        EmployeeEntity employee = new EmployeeEntity();
        employee.setId(id);
        employee.setName("张三");
        employee.setWecomUserId("zhangsan");
        employee.setStatus(status);
        return employee;
    }

    private EmployeeAuthServiceImpl service(boolean devProfile) {
        MockEnvironment environment = new MockEnvironment();
        if (devProfile) {
            environment.setActiveProfiles("dev");
        }
        return new EmployeeAuthServiceImpl(employeeMapper, weComIdentityClient, refreshTokenService, environment);
    }

    @Test
    void directLoginByEmployeeId_rejectedOutsideDev_withoutLookup() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> service(false).login(dto(null, 1L, null), "1.2.3.4"));
        assertEquals(401, e.getHttpStatus());
        assertEquals("员工不存在", e.getMessage());
        verify(employeeMapper, never()).selectById(anyLong());
        verify(refreshTokenService, never()).issueForLogin(anyString(), anyLong(), any(), anyString());
    }

    @Test
    void directLoginByWecomUserId_rejectedOutsideDev() {
        assertThrows(BusinessException.class, () -> service(false).login(dto(null, null, "zhangsan"), "1.2.3.4"));
        verify(employeeMapper, never()).selectByWecomUserId(anyString());
    }

    @Test
    void directLoginByEmployeeId_worksInDev() {
        when(employeeMapper.selectById(1L)).thenReturn(employee(1L, "active"));
        when(refreshTokenService.issueForLogin(eq("employee"), eq(1L), isNull(), eq("1.2.3.4")))
                .thenReturn(TokenPairVo.of("a", "r", 7200L));
        EmployeeLoginVo vo = service(true).login(dto(null, 1L, null), "1.2.3.4");
        assertEquals("a", vo.getAccessToken());
    }

    @Test
    void codeLogin_worksOutsideDev() {
        when(weComIdentityClient.code2user("auth-code")).thenReturn("zhangsan");
        when(employeeMapper.selectByWecomUserId("zhangsan")).thenReturn(employee(1L, "active"));
        when(refreshTokenService.issueForLogin(eq("employee"), eq(1L), isNull(), eq("1.2.3.4")))
                .thenReturn(TokenPairVo.of("a", "r", 7200L));
        EmployeeLoginVo vo = service(false).login(dto("auth-code", null, null), "1.2.3.4");
        assertNotNull(vo);
    }

    @Test
    void inactiveEmployee_sameMessage_asUnknown() {
        when(employeeMapper.selectById(1L)).thenReturn(employee(1L, "inactive"));
        BusinessException inactive = assertThrows(BusinessException.class,
                () -> service(true).login(dto(null, 1L, null), "1.2.3.4"));
        BusinessException unknown = assertThrows(BusinessException.class,
                () -> service(true).login(dto(null, 999L, null), "1.2.3.4"));
        assertEquals(inactive.getMessage(), unknown.getMessage());
        assertEquals(401, inactive.getHttpStatus());
    }

    private static EmployeeLoginDto dto(String code, Long employeeId, String wecomUserId) {
        EmployeeLoginDto dto = new EmployeeLoginDto();
        dto.setCode(code);
        dto.setEmployeeId(employeeId);
        dto.setWecomUserId(wecomUserId);
        return dto;
    }
}
