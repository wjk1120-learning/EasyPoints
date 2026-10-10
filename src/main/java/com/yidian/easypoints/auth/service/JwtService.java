package com.yidian.easypoints.auth.service;

import java.time.Instant;

// JWT 签发与校验（HS256 锁定；无状态验签 + Redis 即时撤销由 RevocationService 承接）
public interface JwtService {

    // 签发结果：令牌本体 + jti（refresh 行 access_jti 列需要）+ 过期时间
    record IssuedAccessToken(String token, String jti, Instant expiresAt) {}

    // 签发 access 令牌（subjectType=admin|employee；ver 取 Redis 当前版本，读失败按 0 降级——登录不依赖 Redis）
    IssuedAccessToken issueAccessToken(String subjectType, long subjectId, String role);

    // 校验并解析（验签 + exp±60s 容差 + iss/aud/typ 三断言 + 算法锁定）；任何失败返回 null
    ParsedToken parse(String token, String expectedTyp);

    // 解析结果：subjectId/角色/jti/版本/过期时间（登出拉黑需 exp 计算剩余 TTL）
    record ParsedToken(long subjectId, String typ, String role, String jti, long ver, Instant expiresAt) {}

    // access 有效期（秒；管理端与员工端各自独立配置）
    long accessTtlSeconds(String subjectType);
}
