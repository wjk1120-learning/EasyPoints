package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.config.JwtProperties;
import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import com.yidian.easypoints.auth.pojo.entity.RefreshTokenEntity;
import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;
import com.yidian.easypoints.auth.service.JwtService;
import com.yidian.easypoints.auth.service.RefreshTokenService;
import com.yidian.easypoints.auth.service.RevocationService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.AdminMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.RefreshTokenMapper;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

// 刷新令牌白名单实现：不透明随机串 256bit、库内只存 SHA-256 哈希、旋转链以 family 为撤销单位
// 并发刷新必须前端单飞；后端对已替换串的重用一律撤族，不做宽限
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    // 泄露检测的安全日志 action（数据库设计 6.8 之外的必要扩展：记 family/subject，不记令牌本体）
    private static final String ACTION_TOKEN_REUSE = "auth.token_reuse";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenMapper refreshTokenMapper;

    private final JwtService jwtService;

    private final RevocationService revocationService;

    private final AdminMapper adminMapper;

    private final OperationLogMapper operationLogMapper;

    private final JwtProperties props;

    // 登录签发：access 先行（jti 记入本族首行），refresh 256bit 随机串
    @Override
    @Transactional
    public TokenPairVo issueForLogin(String subjectType, long subjectId, String role, String ip) {
        JwtService.IssuedAccessToken access = jwtService.issueAccessToken(subjectType, subjectId, role);
        String refreshRaw = newRefreshRaw();
        RefreshTokenEntity row = new RefreshTokenEntity();
        row.setFamilyId(newFamilyId());
        row.setSubjectType(subjectType);
        row.setSubjectId(subjectId);
        row.setTokenHash(sha256Hex(refreshRaw));
        row.setAccessJti(access.jti());
        row.setExpiresAt(Instant.now().plus(refreshTtl(subjectType)));
        row.setCreatedIp(ip);
        refreshTokenMapper.insert(row);
        return TokenPairVo.of(access.token(), refreshRaw, jwtService.accessTtlSeconds(subjectType));
    }

    // 刷新旋转：校验 → 防并发条件替换 → 发新对（同 family）
    @Override
    @Transactional
    public RotationResult rotate(String refreshTokenRaw) {
        if (refreshTokenRaw == null || refreshTokenRaw.isBlank()) {
            throw unauthorized();
        }
        RefreshTokenEntity row = refreshTokenMapper.selectByTokenHash(sha256Hex(refreshTokenRaw));
        if (row == null || row.getRevokedAt() != null || row.getExpiresAt().isBefore(Instant.now())) {
            throw unauthorized();
        }
        // 已被替换的串再次使用 = 疑似窃取：撤族 + 拉黑 + 安全日志
        if (row.getReplacedAt() != null) {
            revokeFamilyAndBlacklist(row.getFamilyId(), row.getSubjectType(), row.getSubjectId());
            throw unauthorized();
        }
        // 条件更新防并发双花：0 行说明另一请求刚完成旋转，本次按重用处理
        if (refreshTokenMapper.markReplaced(row.getId(), Instant.now()) == 0) {
            revokeFamilyAndBlacklist(row.getFamilyId(), row.getSubjectType(), row.getSubjectId());
            throw unauthorized();
        }
        // 管理端旋转需回查 role 重新入 claim（员工端无 role）
        String role = null;
        if ("admin".equals(row.getSubjectType())) {
            AdminEntity admin = adminMapper.selectById(row.getSubjectId());
            if (admin == null) {
                throw unauthorized();
            }
            role = admin.getRole();
        }
        JwtService.IssuedAccessToken access = jwtService.issueAccessToken(row.getSubjectType(), row.getSubjectId(), role);
        String refreshRaw = newRefreshRaw();
        RefreshTokenEntity next = new RefreshTokenEntity();
        next.setFamilyId(row.getFamilyId());
        next.setSubjectType(row.getSubjectType());
        next.setSubjectId(row.getSubjectId());
        next.setTokenHash(sha256Hex(refreshRaw));
        next.setAccessJti(access.jti());
        next.setExpiresAt(Instant.now().plus(refreshTtl(row.getSubjectType())));
        refreshTokenMapper.insert(next);
        return new RotationResult(TokenPairVo.of(access.token(), refreshRaw, jwtService.accessTtlSeconds(row.getSubjectType())),
                row.getSubjectType(), row.getSubjectId());
    }

    // 登出双保险：本 family 撤销 + 当前 access jti 拉黑（写失败抛 500 防"假退出"）
    @Override
    @Transactional
    public void logout(String subjectType, String rawAccessToken, String rawRefreshToken) {
        if (rawAccessToken != null && !rawAccessToken.isBlank()) {
            JwtService.ParsedToken parsed = jwtService.parse(rawAccessToken, subjectType);
            if (parsed != null) {
                Duration ttl = Duration.between(Instant.now(), parsed.expiresAt());
                if (ttl.isNegative() || ttl.isZero()) {
                    ttl = Duration.ofSeconds(1);
                }
                if (!revocationService.blacklistAccess(parsed.jti(), ttl)) {
                    throw BusinessException.internal("服务器错误");
                }
            }
        }
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            RefreshTokenEntity row = refreshTokenMapper.selectByTokenHash(sha256Hex(rawRefreshToken));
            if (row != null && row.getRevokedAt() == null) {
                revokeFamilyAndBlacklist(row.getFamilyId(), row.getSubjectType(), row.getSubjectId());
            }
        }
    }

    // 按主体撤销全部 family（改密/离职联动；版本号联动由调用方另行 INCR）
    @Override
    @Transactional
    public int revokeAllFamilies(String subjectType, long subjectId) {
        for (String jti : refreshTokenMapper.selectActiveAccessJtisBySubject(subjectType, subjectId)) {
            revocationService.blacklistAccess(jti, Duration.ofSeconds(jwtService.accessTtlSeconds(subjectType)));
        }
        return refreshTokenMapper.revokeBySubject(subjectType, subjectId, Instant.now());
    }

    // 撤族 + 拉黑族内活跃 access + 安全日志（记 family/subject，不记令牌本体）
    private void revokeFamilyAndBlacklist(long familyId, String subjectType, long subjectId) {
        for (String jti : refreshTokenMapper.selectActiveAccessJtisByFamilyId(familyId)) {
            revocationService.blacklistAccess(jti, Duration.ofSeconds(jwtService.accessTtlSeconds(subjectType)));
        }
        refreshTokenMapper.revokeByFamilyId(familyId, Instant.now());
        log.warn("检测到退役刷新令牌重用，已撤销会话族: familyId={}, subject={}:{}", familyId, subjectType, subjectId);
        OperationLogEntity logRow = new OperationLogEntity();
        logRow.setActorId("system");
        logRow.setAction(ACTION_TOKEN_REUSE);
        logRow.setPayload(JsonUtil.toJson(Map.of(
                "familyId", familyId, "subjectType", subjectType, "subjectId", subjectId)));
        operationLogMapper.insert(logRow);
    }

    // 刷新令牌有效期（管理端 12h / 员工端 30d）
    private Duration refreshTtl(String subjectType) {
        return "admin".equals(subjectType)
                ? Duration.ofHours(props.getRefreshAdminTtlHours())
                : Duration.ofDays(props.getRefreshEmployeeTtlDays());
    }

    // 生成 256bit 随机串（Base64URL，43 字符）
    private String newRefreshRaw() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // familyId：时间戳左移 + 20bit 随机，多实例下碰撞概率可忽略
    private long newFamilyId() {
        return (System.currentTimeMillis() << 20) | (RANDOM.nextInt() & 0xFFFFF);
    }

    // SHA-256 十六进制哈希（64 字符，与 CHAR(64) 列对齐）
    private String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // JDK 必带 SHA-256，到不了这里
            throw new IllegalStateException(e);
        }
    }

    // 统一的刷新失败（前端回退企微免登/登录页）
    private BusinessException unauthorized() {
        return new BusinessException(401, "刷新令牌无效或已过期");
    }
}
