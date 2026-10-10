package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.pojo.dto.AdminLoginDto;
import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import com.yidian.easypoints.auth.pojo.vo.AdminLoginVo;
import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;
import com.yidian.easypoints.auth.service.AdminAuthService;
import com.yidian.easypoints.auth.service.LoginGuardService;
import com.yidian.easypoints.auth.service.RefreshTokenService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.mapper.AdminDepartmentMapper;
import com.yidian.easypoints.mapper.AdminMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

// 管理端登录：账号不存在与密码错误同文案（不泄露存在性）；失败计数超阈值锁定同文案
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAuthServiceImpl implements AdminAuthService {

    // 统一失败文案（账号不存在/密码错误/锁定期间均为同一句）
    private static final String MSG_BAD_CREDENTIALS = "账号或密码错误";

    // 哑校验哈希（随机串的真实 BCrypt 哈希：账号不存在时也执行同代价校验，等时化防时序侧信道）
    private static final String DUMMY_HASH = "$2a$10$.iiGyNr1y5snl.CZP39dzOB0oQ3evsxKkJ6dqzovnA2wwlXLlDKMW";

    // BCrypt 校验器（spring-security-crypto，常量时间比较；仅此用途，不引入 Security 过滤链）
    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    private final AdminMapper adminMapper;

    private final AdminDepartmentMapper adminDepartmentMapper;

    private final LoginGuardService loginGuardService;

    private final RefreshTokenService refreshTokenService;

    // 登录主流程：防爆破 → 查账号 → BCrypt 校验 → 签发双令牌
    @Override
    public AdminLoginVo login(AdminLoginDto dto, String ip) {
        String username = dto == null || dto.getUsername() == null ? "" : dto.getUsername().trim();
        String password = dto == null ? "" : dto.getPassword();
        // 锁定期间同文案拒绝（不泄露锁定状态）
        if (loginGuardService.isLocked(username, ip)) {
            ENCODER.matches(password, DUMMY_HASH);
            throw unauthorized();
        }
        AdminEntity admin = adminMapper.selectByUsername(username);
        if (admin == null) {
            // 等时化：账号不存在也执行一次哑 BCrypt 校验，防响应耗时差异泄露账号存在性
            ENCODER.matches(password, DUMMY_HASH);
            throw unauthorized();
        }
        if (!ENCODER.matches(password, admin.getPasswordHash())) {
            loginGuardService.recordFailure(username, ip);
            throw unauthorized();
        }
        loginGuardService.clear(username, ip);
        TokenPairVo tokens = refreshTokenService.issueForLogin("admin", admin.getId(), admin.getRole(), ip);
        List<Long> departmentIds = adminDepartmentMapper.selectDepartmentIdsByAdminId(admin.getId());
        return new AdminLoginVo(tokens.getAccessToken(), tokens.getAccessToken(), tokens.getRefreshToken(),
                tokens.getTokenType(), tokens.getExpiresIn(), new AdminLoginVo.AdminBriefVo(admin.getId(),
                admin.getUsername(), admin.getName(), admin.getRole(), departmentIds));
    }

    // 统一 401
    private BusinessException unauthorized() {
        return new BusinessException(401, MSG_BAD_CREDENTIALS);
    }
}
