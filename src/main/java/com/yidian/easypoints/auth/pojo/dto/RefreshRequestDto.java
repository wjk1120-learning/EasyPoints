package com.yidian.easypoints.auth.pojo.dto;

import lombok.Data;

// 刷新令牌入参（刷新与登出共用）
@Data
public class RefreshRequestDto {

    // 刷新令牌明文（仅出现在请求/响应中一次，库内存 SHA-256 哈希）
    private String refreshToken;
}
