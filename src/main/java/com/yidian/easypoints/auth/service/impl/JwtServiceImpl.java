package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.config.JwtProperties;
import com.yidian.easypoints.auth.service.JwtService;
import com.yidian.easypoints.auth.service.RevocationService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

// 令牌签发与校验唯一入口：验签（HS256 锁定）+ exp（±60s 容差）+ iss/aud/typ 三断言，全部离线完成
// 校验失败返回 null（调用方统一回 401），不往外抛异常；日志不打印令牌本体与密钥
@Slf4j
@Service
@RequiredArgsConstructor
public class JwtServiceImpl implements JwtService {

    // exp 校验时钟容差（秒），依赖服务器 NTP 对时
    private static final long CLOCK_SKEW_SECONDS = 60;

    // 主体类型常量（与 claims.typ 取值一致）
    public static final String TYP_ADMIN = "admin";

    public static final String TYP_EMPLOYEE = "employee";

    private final JwtProperties props;

    private final RevocationService revocationService;

    private SecretKey key;

    // 签发密钥初始化（dev 允许默认值便于启动；prod 由 JwtSecretProdChecker 强校验）
    @PostConstruct
    public void init() {
        this.key = Keys.hmacShaKeyFor(props.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    // 签发 access 令牌：iss/aud/sub/typ/role/jti/ver/iat/nbf/exp
    @Override
    public IssuedAccessToken issueAccessToken(String subjectType, long subjectId, String role) {
        Instant now = Instant.now();
        Instant exp = now.plusSeconds(accessTtlSeconds(subjectType));
        String jti = UUID.randomUUID().toString();
        var builder = Jwts.builder()
                .issuer(JwtProperties.ISSUER)
                .audience().add(audienceOf(subjectType)).and()
                .subject(String.valueOf(subjectId))
                .id(jti)
                .claim("typ", subjectType)
                .claim("ver", revocationService.currentVersion(subjectType, subjectId))
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now))
                .expiration(Date.from(exp));
        // 员工端令牌无 role claim（双端结构差异即混用防线之一）
        if (role != null) {
            builder.claim("role", role);
        }
        return new IssuedAccessToken(builder.signWith(key, Jwts.SIG.HS256).compact(), jti, exp);
    }

    // 校验通过返回完整解析结果，失败返回 null
    @Override
    public ParsedToken parse(String token, String expectedTyp) {
        try {
            Jws<Claims> jws = Jwts.parser()
                    .verifyWith(key)                                  // 验签 + exp 均在此完成（±60s 容差）
                    .requireIssuer(JwtProperties.ISSUER)
                    .requireAudience(audienceOf(expectedTyp))        // aud 与 typ 双保险防双端混用
                    .clockSkewSeconds(CLOCK_SKEW_SECONDS)
                    .build()
                    .parseSignedClaims(token);
            // 算法锁定：显式断言 HS256，防算法混淆攻击
            if (!"HS256".equals(jws.getHeader().getAlgorithm())) {
                log.warn("JWT 算法非 HS256，拒绝: {}", jws.getHeader().getAlgorithm());
                return null;
            }
            Claims claims = jws.getPayload();
            String typ = claims.get("typ", String.class);
            if (!expectedTyp.equals(typ)) {
                return null;
            }
            long subjectId = Long.parseLong(claims.getSubject());
            Object verRaw = claims.get("ver");
            long ver = verRaw instanceof Number n ? n.longValue() : 0L;
            Instant exp = claims.getExpiration().toInstant();
            return new ParsedToken(subjectId, typ, claims.get("role", String.class), claims.getId(), ver, exp);
        } catch (JwtException | IllegalArgumentException e) {
            // 验签失败/过期/格式非法；只记异常消息，不落令牌内容
            log.info("JWT 校验失败: {}", e.getMessage());
            return null;
        }
    }

    // access 有效期（秒）：管理端 12h（文档契约）/ 员工端 2h，各自独立配置
    @Override
    public long accessTtlSeconds(String subjectType) {
        return TYP_ADMIN.equals(subjectType)
                ? props.getAdminAccessTtlMinutes() * 60L
                : props.getAccessTtlMinutes() * 60L;
    }

    // 主体类型 → 受众标识
    private String audienceOf(String subjectType) {
        return TYP_ADMIN.equals(subjectType) ? JwtProperties.AUDIENCE_ADMIN : JwtProperties.AUDIENCE_EMPLOYEE;
    }
}
