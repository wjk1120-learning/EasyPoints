package com.yidian.easypoints.auth.controller;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.dto.EmployeeLoginDto;
import com.yidian.easypoints.auth.pojo.dto.RefreshRequestDto;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.auth.pojo.vo.EmployeeLoginVo;
import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;
import com.yidian.easypoints.auth.service.EmployeeAuthService;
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

// 员工端认证：企微免登/联调直登（公开）/ 刷新（公开）/ 登出（可选调用）
@RestController
@RequestMapping("/miniapp/auth")
@RequiredArgsConstructor
public class MiniappAuthController {

    private final EmployeeAuthService employeeAuthService;

    private final RefreshTokenService refreshTokenService;

    // 员工端登录（无记录或 inactive 同码同文案 401 员工不存在，不自动创建）
    @PostMapping("/login")
    public BaseResult<EmployeeLoginVo> login(@RequestBody EmployeeLoginDto dto, HttpServletRequest request) {
        return BaseResult.success(employeeAuthService.login(dto, ServletUtil.clientIp(request)));
    }

    // 刷新令牌（旋转发放；失败前端回退企微免登）
    @PostMapping("/refresh")
    public BaseResult<TokenPairVo> refresh(@RequestBody RefreshRequestDto dto) {
        return BaseResult.success(refreshTokenService.rotate(dto == null ? null : dto.getRefreshToken()).tokens());
    }

    // 登出（撤本 family + 当前 access 拉黑；小程序端可选调用）
    @PostMapping("/logout")
    public BaseResult<Void> logout(@CurrentEmployee EmployeeIdentity employee,
                                   @RequestHeader(value = "Authorization", required = false) String authorization,
                                   @RequestBody(required = false) RefreshRequestDto dto) {
        String rawAccess = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim() : null;
        refreshTokenService.logout("employee", rawAccess, dto == null ? null : dto.getRefreshToken());
        return BaseResult.success();
    }
}
