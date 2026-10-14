package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.config.JwtProperties;
import com.yidian.easypoints.auth.service.RevocationService;
import com.yidian.easypoints.common.util.RedisCallUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

// Redis 即时撤销：黑名单（jti）+ 版本号（主体）合并实现，校验用一次 MGET 完成
// 降级语义：双端 fail-open（Redis 故障放行并告警）——JWT 验签仍离线强校验，
// 管理端账号/员工端在职状态每请求实时查库兜底；仅"即时撤销"能力在故障窗口内失效
@Slf4j
@Service
@RequiredArgsConstructor
public class RevocationServiceImpl implements RevocationService {

    private final StringRedisTemplate redis;

    private final JwtProperties props;

    // jti 入黑名单（TTL=剩余有效期）；Redis 故障返回 false 由调用方决定是否报错
    @Override
    public boolean blacklistAccess(String jti, Duration ttl) {
        return RedisCallUtil.run(redis, () ->
                redis.opsForValue().set(props.getBlacklistPrefix() + jti, "1", ttl));
    }

    // 主体版本号 +1（只 INCR 永不 DEL，DEL 会让 ver=0 旧令牌复活）
    @Override
    public void incrementVersion(String subjectType, long subjectId) {
        RedisCallUtil.call(redis, () ->
                redis.opsForValue().increment(props.getTokenverPrefix() + subjectType + ":" + subjectId));
    }

    // 读取当前版本号（不存在/故障均按 0）
    @Override
    public long currentVersion(String subjectType, long subjectId) {
        String value = RedisCallUtil.call(redis, () ->
                redis.opsForValue().get(props.getTokenverPrefix() + subjectType + ":" + subjectId));
        return value == null ? 0L : Long.parseLong(value);
    }

    // 一次 MGET 完成黑名单与版本校验（避免每请求两次往返）
    @Override
    public RevocationCheck checkAccess(String jti, String subjectType, long subjectId, long tokenVer) {
        List<String> values = RedisCallUtil.call(redis, () ->
                redis.opsForValue().multiGet(List.of(
                        props.getBlacklistPrefix() + jti,
                        props.getTokenverPrefix() + subjectType + ":" + subjectId)));
        if (values == null) {
            return new RevocationCheck(false, false, true);
        }
        boolean blacklisted = values.get(0) != null;
        long current = values.get(1) == null ? 0L : Long.parseLong(values.get(1));
        return new RevocationCheck(blacklisted, tokenVer < current, false);
    }
}
