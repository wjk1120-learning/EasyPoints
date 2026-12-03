package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.util.RedisCallUtil;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.service.WeComClient;
import com.yidian.easypoints.wecom.service.WeComTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

// token 缓存实现：Redis 不可用时每次直调 gettoken（仅可用性受损，不影响正确性）
@Slf4j
@Service
@RequiredArgsConstructor
public class WeComTokenServiceImpl implements WeComTokenService {

    // token 缓存 key（多实例共享）
    private static final String CACHE_KEY = "easypoints:wecom:access-token";

    // 获取互斥锁 key
    private static final String LOCK_KEY = "easypoints:lock:wecom-token";

    // 缓存 TTL 提前量（秒，防临界过期）
    private static final long TTL_BUFFER_SECONDS = 300;

    // 企微 token 有效期（秒，文档标称 7200）
    private static final long DEFAULT_EXPIRES_IN = 7200;

    private final StringRedisTemplate redis;

    private final WeComClient weComClient;

    private final RedisLockService redisLockService;

    private final WeComProperties props;

    // 取可用 access_token（缓存优先 + 锁互斥刷新）
    @Override
    public String accessToken() {
        if (!props.configured()) {
            return null;
        }
        String cached = RedisCallUtil.call(redis, () -> redis.opsForValue().get(CACHE_KEY));
        if (cached != null) {
            return cached;
        }
        RedisLockService.LockResult lock = redisLockService.tryLock(LOCK_KEY, 10);
        if (lock == RedisLockService.LockResult.CONFLICT) {
            // 他实例刷新中：短暂等待后重读缓存；仍无则直接获取（企微重复 gettoken 返回同 token，风险可接受）
            sleepQuietly(300);
            String retried = RedisCallUtil.call(redis, () -> redis.opsForValue().get(CACHE_KEY));
            if (retried != null) {
                return retried;
            }
        }
        try {
            String token = weComClient.fetchAccessToken();
            if (token != null) {
                RedisCallUtil.run(redis, () -> redis.opsForValue()
                        .set(CACHE_KEY, token, java.time.Duration.ofSeconds(DEFAULT_EXPIRES_IN - TTL_BUFFER_SECONDS)));
            }
            return token;
        } finally {
            if (lock == RedisLockService.LockResult.ACQUIRED) {
                redisLockService.unlock(LOCK_KEY);
            }
        }
    }

    // 作废缓存的 token（下次 accessToken() 重新 gettoken；可信IP等配置变更致旧 token 被企微作废时调用）
    @Override
    public void invalidate() {
        RedisCallUtil.run(redis, () -> redis.delete(CACHE_KEY));
    }

    // 静默等待
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
