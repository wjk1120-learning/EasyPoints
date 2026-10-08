package com.yidian.easypoints.auth.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// 令牌对（登录/刷新响应载荷；登出走 data:null）
@Data
@AllArgsConstructor
@NoArgsConstructor
public class TokenPairVo {

    // 访问令牌（JWT/HS256，2h；内存持有）
    private String accessToken;

    // 刷新令牌（不透明随机串；storage 持有）
    private String refreshToken;

    // 令牌类型（固定 Bearer）
    private String tokenType;

    // access 有效期（秒）
    private long expiresIn;

    // 组装令牌对（tokenType 固定 Bearer）
    public static TokenPairVo of(String accessToken, String refreshToken, long expiresInSeconds) {
        return new TokenPairVo(accessToken, refreshToken, "Bearer", expiresInSeconds);
    }
}
