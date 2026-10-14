package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.config.JwtProperties;
import com.yidian.easypoints.auth.service.JwtService;
import com.yidian.easypoints.auth.service.RevocationService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.mapper.AdminMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.RefreshTokenMapper;
import com.yidian.easypoints.auth.pojo.entity.RefreshTokenEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 刷新令牌旋转单测：重用撤族、并发双花兜底、失效路径与旋转链完整性
class RefreshTokenServiceImplTest {

    private final RefreshTokenMapper refreshTokenMapper = mock(RefreshTokenMapper.class);

    private final JwtService jwtService = mock(JwtService.class);

    private final RevocationService revocationService = mock(RevocationService.class);

    private final AdminMapper adminMapper = mock(AdminMapper.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final RefreshTokenServiceImpl service = new RefreshTokenServiceImpl(refreshTokenMapper, jwtService,
            revocationService, adminMapper, operationLogMapper, new JwtProperties());

    private static String sha256Hex(String raw) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RefreshTokenEntity row(long id, long familyId, Instant replacedAt, Instant revokedAt,
                                          Instant expiresAt) {
        RefreshTokenEntity row = new RefreshTokenEntity();
        row.setId(id);
        row.setFamilyId(familyId);
        row.setSubjectType("employee");
        row.setSubjectId(1L);
        row.setTokenHash(sha256Hex("raw-token"));
        row.setAccessJti("jti-old");
        row.setReplacedAt(replacedAt);
        row.setRevokedAt(revokedAt);
        row.setExpiresAt(expiresAt);
        return row;
    }

    @Test
    void rotate_reuseOfReplacedToken_revokesFamilyAndThrows401() {
        when(refreshTokenMapper.selectByTokenHash(sha256Hex("raw-token")))
                .thenReturn(row(7L, 100L, Instant.now(), null, Instant.now().plusSeconds(3600)));
        when(refreshTokenMapper.selectActiveAccessJtisByFamilyId(100L)).thenReturn(List.of("jti-old"));

        BusinessException e = assertThrows(BusinessException.class, () -> service.rotate("raw-token"));
        assertEquals(401, e.getHttpStatus());
        verify(refreshTokenMapper).revokeByFamilyId(eq(100L), any());
        verify(revocationService).blacklistAccess(eq("jti-old"), any(Duration.class));
        verify(operationLogMapper).insert(any());
        verify(refreshTokenMapper, never()).insert(any());
    }

    @Test
    void rotate_concurrentMarkReplacedZero_treatedAsReuse() {
        when(refreshTokenMapper.selectByTokenHash(sha256Hex("raw-token")))
                .thenReturn(row(7L, 100L, null, null, Instant.now().plusSeconds(3600)));
        when(refreshTokenMapper.markReplaced(eq(7L), any())).thenReturn(0);
        when(refreshTokenMapper.selectActiveAccessJtisByFamilyId(100L)).thenReturn(List.of());

        assertEquals(401, assertThrows(BusinessException.class, () -> service.rotate("raw-token")).getHttpStatus());
        verify(refreshTokenMapper).revokeByFamilyId(eq(100L), any());
    }

    @Test
    void rotate_unknownOrExpiredOrRevoked_throws401_withoutRevocation() {
        when(refreshTokenMapper.selectByTokenHash(sha256Hex("raw-token"))).thenReturn(null);
        assertEquals(401, assertThrows(BusinessException.class, () -> service.rotate("raw-token")).getHttpStatus());

        when(refreshTokenMapper.selectByTokenHash(sha256Hex("raw-token")))
                .thenReturn(row(7L, 100L, null, null, Instant.now().minusSeconds(60)));
        assertEquals(401, assertThrows(BusinessException.class, () -> service.rotate("raw-token")).getHttpStatus());

        when(refreshTokenMapper.selectByTokenHash(sha256Hex("raw-token")))
                .thenReturn(row(7L, 100L, null, Instant.now(), Instant.now().plusSeconds(3600)));
        assertEquals(401, assertThrows(BusinessException.class, () -> service.rotate("raw-token")).getHttpStatus());

        verify(refreshTokenMapper, never()).revokeByFamilyId(anyLong(), any());
        verify(revocationService, never()).blacklistAccess(any(), any());
    }

    @Test
    void rotate_happyPath_keepsFamily_andStoresHashNotRaw() {
        when(refreshTokenMapper.selectByTokenHash(sha256Hex("raw-token")))
                .thenReturn(row(7L, 100L, null, null, Instant.now().plusSeconds(3600)));
        when(refreshTokenMapper.markReplaced(eq(7L), any())).thenReturn(1);
        when(jwtService.accessTtlSeconds("employee")).thenReturn(7200L);
        when(jwtService.issueAccessToken(eq("employee"), eq(1L), isNull()))
                .thenReturn(new JwtService.IssuedAccessToken("access-tok", "jti-new", Instant.now().plusSeconds(7200)));

        RefreshTokenServiceImpl.RotationResult result = service.rotate("raw-token");

        assertEquals("access-tok", result.tokens().getAccessToken());
        String rawNew = result.tokens().getRefreshToken();
        ArgumentCaptor<RefreshTokenEntity> inserted = ArgumentCaptor.forClass(RefreshTokenEntity.class);
        verify(refreshTokenMapper).insert(inserted.capture());
        assertEquals(100L, inserted.getValue().getFamilyId());
        assertEquals("jti-new", inserted.getValue().getAccessJti());
        assertNotEquals(rawNew, inserted.getValue().getTokenHash());
        assertEquals(sha256Hex(rawNew), inserted.getValue().getTokenHash());
    }
}
