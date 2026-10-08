package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.pojo.dto.EmployeeLoginDto;
import com.yidian.easypoints.auth.pojo.vo.EmployeeLoginVo;
import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;
import com.yidian.easypoints.auth.service.EmployeeAuthService;
import com.yidian.easypoints.auth.service.RefreshTokenService;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.WeComIdentityClient;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.mapper.EmployeeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

// 员工端登录实现：查无记录与 inactive 同码同文案，不泄露在职状态；不自动创建员工
// 直登（employeeId/wecomUserId）仅 dev profile 开放，生产只收企微免登 code
@Service
@RequiredArgsConstructor
public class EmployeeAuthServiceImpl implements EmployeeAuthService {

    // 统一失败文案
    private static final String MSG_EMPLOYEE_NOT_FOUND = "员工不存在";

    private final EmployeeMapper employeeMapper;

    private final WeComIdentityClient weComIdentityClient;

    private final RefreshTokenService refreshTokenService;

    private final Environment environment;

    // 登录主流程：解析入参定位员工 → 在职校验 → 签发双令牌
    @Override
    public EmployeeLoginVo login(EmployeeLoginDto dto, String ip) {
        EmployeeEntity employee = resolveEmployee(dto);
        if (employee == null || !"active".equals(employee.getStatus())) {
            throw notFound();
        }
        TokenPairVo tokens = refreshTokenService.issueForLogin("employee", employee.getId(), null, ip);
        return new EmployeeLoginVo(tokens.getAccessToken(), tokens.getRefreshToken(), tokens.getTokenType(),
                tokens.getExpiresIn(),
                new EmployeeLoginVo.EmployeeBriefVo(employee.getId(), employee.getName(), employee.getWecomUserId(),
                        employee.getDepartmentId(), employee.getStatus()));
    }

    // 按入参优先级定位员工：code（生产免登）> employeeId（联调）> wecomUserId（联调）
    private EmployeeEntity resolveEmployee(EmployeeLoginDto dto) {
        if (dto == null) {
            return null;
        }
        if (dto.getCode() != null && !dto.getCode().isBlank()) {
            // 企微链路：code → wecomUserId → 员工（client 失败统一 401 员工不存在）
            String wecomUserId = weComIdentityClient.code2user(dto.getCode().trim());
            return employeeMapper.selectByWecomUserId(wecomUserId);
        }
        // 直登仅 dev profile 开放（与 DevHeaderIdentityFilter 同一门控）；非 dev 一律视同查无记录
        boolean wantsDirectLogin = dto.getEmployeeId() != null
                || (dto.getWecomUserId() != null && !dto.getWecomUserId().isBlank());
        if (wantsDirectLogin && !environment.acceptsProfiles(Profiles.of("dev"))) {
            return null;
        }
        if (dto.getEmployeeId() != null) {
            return employeeMapper.selectById(dto.getEmployeeId());
        }
        if (dto.getWecomUserId() != null && !dto.getWecomUserId().isBlank()) {
            return employeeMapper.selectByWecomUserId(dto.getWecomUserId().trim());
        }
        return null;
    }

    // 统一 401（同码同文案）
    private BusinessException notFound() {
        return new BusinessException(401, MSG_EMPLOYEE_NOT_FOUND);
    }
}
