package com.yidian.easypoints.auth.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.dto.AdminLoginDto;
import com.yidian.easypoints.auth.pojo.dto.RefreshRequestDto;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.pojo.vo.AdminLoginVo;
import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;
import com.yidian.easypoints.auth.service.AdminAuthService;
import com.yidian.easypoints.auth.service.RefreshTokenService;
import com.yidian.easypoints.common.util.ServletUtil;
import com.yidian.easypoints.common.response.BaseResult;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 管理端认证：登录（公开）/ 刷新（公开，旋转发放）/ 登出（双端令牌）
@RestController
@RequestMapping("/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    private final RefreshTokenService refreshTokenService;

    // 管理端登录（401 文案统一：账号或密码错误）
    @PostMapping("/login")
    public BaseResult<AdminLoginVo> login(@RequestBody AdminLoginDto dto, HttpServletRequest request) {
        return BaseResult.success(adminAuthService.login(dto, ServletUtil.clientIp(request)));
    }

    // 刷新令牌（旋转发放，旧串作废；无效/过期/泄露 → 401 刷新令牌无效或已过期）
    @PostMapping("/refresh")
    public BaseResult<TokenPairVo> refresh(@RequestBody RefreshRequestDto dto) {
        return BaseResult.success(refreshTokenService.rotate(dto == null ? null : dto.getRefreshToken()).tokens());
    }

    // 登出（撤本 refresh family + 当前 access jti 入黑名单立即失效；黑名单写失败报错防"假退出"）
    @PostMapping("/logout")
    public BaseResult<Void> logout(@CurrentAdmin AdminIdentity admin,
                                   @RequestHeader(value = "Authorization", required = false) String authorization,
                                   @RequestBody(required = false) RefreshRequestDto dto) {
        String rawAccess = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim() : null;
        refreshTokenService.logout("admin", rawAccess, dto == null ? null : dto.getRefreshToken());
        return BaseResult.success();
    }
}
