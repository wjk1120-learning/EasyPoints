package com.yidian.easypoints.auth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 双令牌配置（easypoints.jwt）：TTL、Redis 前缀、登录防爆破阈值
@Data
@ConfigurationProperties("easypoints.jwt")
public class JwtProperties {

    // 开发默认密钥（≥32 字节满足 jjwt 强制要求；prod 出现该值即拒绝启动）
    public static final String DEV_DEFAULT_SECRET = "easypoints-dev-secret-0123456789abcdef";

    // HS256 密钥（≥32 字节；只走环境变量，严禁入库/日志；prod 缺失或为默认值启动即失败）
    private String secret = DEV_DEFAULT_SECRET;

    // 双端 access 有效期（分钟）：员工端使用
    private int accessTtlMinutes = 120;

    // 管理端 access 有效期（分钟）：12h（管理端文档契约：单 token 12h 足覆盖一个工作日，前端可不接刷新）
    private int adminAccessTtlMinutes = 720;

    // 管理端 refresh 有效期（小时）
    private int refreshAdminTtlHours = 12;

    // 员工端 refresh 有效期（天）
    private int refreshEmployeeTtlDays = 30;

    // access 黑名单 Redis key 前缀（按 jti）
    private String blacklistPrefix = "easypoints:auth:blacklist:";

    // 主体令牌版本号 Redis key 前缀（只 INCR 永不 DEL；DEL 会让 ver=0 旧令牌复活）
    private String tokenverPrefix = "easypoints:auth:tokenver:";

    // 登录防爆破阈值
    private Guard guard = new Guard();

    // 防爆破参数（按 username+IP 计数；Redis 故障放行退化）
    @Data
    public static class Guard {

        // 连续失败 N 次后锁定
        private int maxFailures = 5;

        // 锁定时长（分钟）
        private int lockMinutes = 10;
    }

    // 令牌签发方标识
    public static final String ISSUER = "easy-points";

    // 管理端受众（aud 与 typ 双保险防双端令牌混用）
    public static final String AUDIENCE_ADMIN = "admin-api";

    // 员工端受众
    public static final String AUDIENCE_EMPLOYEE = "employee-api";
}
