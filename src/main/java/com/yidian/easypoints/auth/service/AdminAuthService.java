package com.yidian.easypoints.auth.service;

public interface AdminAuthService {

    // 管理端登录：BCrypt 常量时间校验 + 等时化哑校验 + 防爆破计数
    com.yidian.easypoints.auth.pojo.vo.AdminLoginVo login(com.yidian.easypoints.auth.pojo.dto.AdminLoginDto dto, String ip);
}
