package com.yidian.easypoints.auth.pojo.dto;

import lombok.Data;

// 管理端登录入参
@Data
public class AdminLoginDto {

    // 登录名
    private String username;

    // 密码（BCrypt 校验；错误文案与账号不存在一致，不泄露存在性）
    private String password;
}
