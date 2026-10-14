package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.config.JwtProperties;
import com.yidian.easypoints.auth.service.JwtService;
import com.yidian.easypoints.auth.service.RevocationService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

// JWT 签发/校验单测（HS256 锁定、iss/aud/typ 三断言、±60s 容差、ver 携带）
class JwtServiceImplTest {

    // 测试密钥（≥32 字节）
    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    // 无 Redis 的版本号桩（恒 0，登录签发不依赖 Redis 的降级语义）
    private static final RevocationService STUB = new RevocationService() {
        @Override
        public boolean blacklistAccess(String jti, Duration ttl) {
            return true;
        }

        @Override
        public void incrementVersion(String subjectType, long subjectId) {
        }

        @Override
        public long currentVersion(String subjectType, long subjectId) {
            return 0;
        }

        @Override
        public RevocationCheck checkAccess(String jti, String subjectType, long subjectId, long tokenVer) {
            return new RevocationCheck(false, false, false);
        }
    };

    // 构造被测服务
    private JwtServiceImpl service() {
        JwtProperties props = new JwtProperties();
        props.setSecret(SECRET);
        props.setAccessTtlMinutes(120);
        props.setAdminAccessTtlMinutes(720);
        JwtServiceImpl service = new JwtServiceImpl(props, STUB);
        service.init();
        return service;
    }

    @Test
    void issueAndParse_shouldRoundTripAdminToken() {
        JwtServiceImpl service = service();
        JwtService.IssuedAccessToken issued = service.issueAccessToken("admin", 42L, "hr_admin");
        assertNotNull(issued.jti());
        JwtService.ParsedToken parsed = service.parse(issued.token(), "admin");
        assertNotNull(parsed);
        assertEquals(42L, parsed.subjectId());
        assertEquals("hr_admin", parsed.role());
        assertEquals(issued.jti(), parsed.jti());
        assertEquals(0L, parsed.ver());
        // 管理端有效期≈720 分钟（12h，文档契约；员工端为 120 分钟）
        assertEquals(Duration.ofMinutes(720).toSeconds(),
                Duration.between(Instant.now(), parsed.expiresAt()).toSeconds(), 5);
    }

    @Test
    void accessTtl_shouldDifferBySubjectType() {
        JwtServiceImpl service = service();
        assertEquals(Duration.ofMinutes(720).toSeconds(), service.accessTtlSeconds("admin"));
        assertEquals(Duration.ofMinutes(120).toSeconds(), service.accessTtlSeconds("employee"));
    }

    @Test
    void parse_shouldRejectCrossEndpointToken() {
        // 管理端令牌不能过员工端校验（aud/typ 双保险）
        JwtServiceImpl service = service();
        String adminToken = service.issueAccessToken("admin", 1L, "super_admin").token();
        assertNull(service.parse(adminToken, "employee"));
        String employeeToken = service.issueAccessToken("employee", 2L, null).token();
        assertNull(service.parse(employeeToken, "admin"));
    }

    @Test
    void parse_shouldAcceptExpiredWithinSkewAndRejectBeyond() {
        JwtServiceImpl service = service();
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        // 过期 30s：在 ±60s 容差内，放行
        String within = Jwts.builder()
                .issuer(JwtProperties.ISSUER)
                .audience().add(JwtProperties.AUDIENCE_ADMIN).and()
                .subject("7")
                .id("jti-1")
                .claim("typ", "admin")
                .claim("ver", 0)
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(30)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        assertNotNull(service.parse(within, "admin"));
        // 过期 120s：超出容差，拒绝
        String beyond = Jwts.builder()
                .issuer(JwtProperties.ISSUER)
                .audience().add(JwtProperties.AUDIENCE_ADMIN).and()
                .subject("7")
                .id("jti-2")
                .claim("typ", "admin")
                .claim("ver", 0)
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(120)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        assertNull(service.parse(beyond, "admin"));
    }

    @Test
    void parse_shouldRejectWrongIssuerOrSignature() {
        JwtServiceImpl service = service();
        // 错误 iss
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String wrongIssuer = Jwts.builder()
                .issuer("other-system")
                .audience().add(JwtProperties.AUDIENCE_ADMIN).and()
                .subject("7").id("jti-3").claim("typ", "admin")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(key, Jwts.SIG.HS256).compact();
        assertNull(service.parse(wrongIssuer, "admin"));
        // 错误签名密钥
        SecretKey otherKey = Keys.hmacShaKeyFor("abcdef0123456789abcdef0123456789".getBytes(StandardCharsets.UTF_8));
        String wrongSignature = Jwts.builder()
                .issuer(JwtProperties.ISSUER)
                .audience().add(JwtProperties.AUDIENCE_ADMIN).and()
                .subject("7").id("jti-4").claim("typ", "admin")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(otherKey, Jwts.SIG.HS256).compact();
        assertNull(service.parse(wrongSignature, "admin"));
    }

    @Test
    void parse_shouldReturnNullForGarbage() {
        assertNull(service().parse("not-a-jwt", "admin"));
        assertNull(service().parse("", "admin"));
        assertNull(service().parse(null, "admin"));
    }
}
