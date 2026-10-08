package com.yidian.easypoints.common.service;

import com.yidian.easypoints.common.util.RedisCallUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

// Redis 分布式锁与短窗幂等锁（SET NX EX + value=实例标识 + Lua 比对删除防误删他人锁）
// 降级语义：幂等锁 Redis 故障按放行退化（不挡业务）；互斥锁返回 DEGRADED 由调用方决定（outbox 靠原子认领兜底继续）
@Component
@RequiredArgsConstructor
public class RedisLockService {

    // 只删除自己持有的锁：值比对通过才 DEL，防超时后误删他人锁
    private static final String UNLOCK_LUA =
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end";

    private final StringRedisTemplate redis;

    // 本实例标识（锁 value，区分持锁者）
    private final String instanceId = UUID.randomUUID().toString();

    // 互斥锁获取结果：ACQUIRED=拿到；CONFLICT=他人持有；DEGRADED=Redis 故障（调用方按需继续，原子认领兜底）
    public enum LockResult { ACQUIRED, CONFLICT, DEGRADED }

    // 短窗幂等锁（下单/申请/投票提交防双击）：拿到返回 true；命中或 Redis 故障均放行由业务兜底
    public boolean tryAcquire(String key, long ttlSeconds) {
        Boolean ok = RedisCallUtil.call(redis, () ->
                redis.opsForValue().setIfAbsent(key, instanceId, Duration.ofSeconds(ttlSeconds)));
        // null=Redis 故障 → 放行退化（幂等/锁按放行退化，不挡业务）
        return ok == null || ok;
    }

    // 获取互斥锁（outbox worker 跨实例互斥、企微 token 获取互斥）
    public LockResult tryLock(String key, long ttlSeconds) {
        Boolean ok = RedisCallUtil.call(redis, () ->
                redis.opsForValue().setIfAbsent(key, instanceId, Duration.ofSeconds(ttlSeconds)));
        if (ok == null) {
            return LockResult.DEGRADED;
        }
        return ok ? LockResult.ACQUIRED : LockResult.CONFLICT;
    }

    // 释放互斥锁（仅删自己持有的；Redis 故障时静默，锁到期自动释放兜底）
    public void unlock(String key) {
        RedisCallUtil.call(redis, () ->
                redis.execute(new DefaultRedisScript<>(UNLOCK_LUA, Long.class), List.of(key), instanceId));
    }
}
