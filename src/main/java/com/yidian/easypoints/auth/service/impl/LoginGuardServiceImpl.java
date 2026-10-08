package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.config.JwtProperties;
import com.yidian.easypoints.auth.service.LoginGuardService;
import com.yidian.easypoints.common.util.RedisCallUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

// 防爆破计数实现：key=easypoints:auth:guard:{username}:{ip}，计数窗口=锁定时长
@Service
@RequiredArgsConstructor
public class LoginGuardServiceImpl implements LoginGuardService {

    private final StringRedisTemplate redis;

    private final JwtProperties props;

    // 是否锁定（计数 ≥ 阈值；Redis 故障视为未锁定——放行退化）
    @Override
    public boolean isLocked(String username, String ip) {
        String count = RedisCallUtil.call(redis, () -> redis.opsForValue().get(key(username, ip)));
        if (count == null) {
            return false;
        }
        try {
            return Long.parseLong(count) >= props.getGuard().getMaxFailures();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // 记录失败：INCR，首条设置 TTL（窗口滑动至最后一次失败起算锁定时长）
    @Override
    public void recordFailure(String username, String ip) {
        RedisCallUtil.call(redis, () -> {
            Long count = redis.opsForValue().increment(key(username, ip));
            if (count != null && count == 1) {
                redis.expire(key(username, ip), Duration.ofMinutes(props.getGuard().getLockMinutes()));
            }
            return count;
        });
    }

    // 登录成功清零
    @Override
    public void clear(String username, String ip) {
        RedisCallUtil.call(redis, () -> redis.delete(key(username, ip)));
    }

    // 计数 key（按用户名+IP 双维度）
    private String key(String username, String ip) {
        return "easypoints:auth:guard:" + username + ":" + ip;
    }
}
