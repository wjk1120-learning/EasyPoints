package com.yidian.easypoints.auth.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

// prod 密钥强校验：缺失/默认值/长度不足直接拒绝启动，不能拖到运行期每个请求 500
@Profile("prod")
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(JwtProperties.class)
public class JwtSecretProdChecker {

    private final JwtProperties props;

    // 启动即校验（≥32 字节且非开发默认值）
    @jakarta.annotation.PostConstruct
    public void verify() {
        String secret = props.getSecret();
        if (secret == null || secret.isBlank() || JwtProperties.DEV_DEFAULT_SECRET.equals(secret)
                || secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET 未配置或为默认值/长度不足（需≥32字节），应用拒绝启动");
        }
    }
}
