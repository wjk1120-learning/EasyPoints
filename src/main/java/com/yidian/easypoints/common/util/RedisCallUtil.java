package com.yidian.easypoints.common.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.function.Supplier;

// Redis 调用统一包装：连接故障时返回 null 且限频告警（每 60s 至多一条，防每请求刷屏）
// 红线：Redis 只承担即时撤销/幂等锁/可丢弃缓存，任何调用方不得因 Redis 故障影响业务正确性
// 工具类禁止实例化
@Slf4j
public final class RedisCallUtil {

    // 告警限频窗口（毫秒）
    private static final long WARN_INTERVAL_MS = 60_000;

    // 上次告警时间（单机限频足够：目的只是防日志刷屏）
    private static volatile long lastWarnAt = 0;

    private RedisCallUtil() {}

    // 执行 Redis 调用；故障返回 null，调用方按场景降级（fail-open / fail-closed / 放行退化）
    public static <T> T call(StringRedisTemplate redis, Supplier<T> action) {
        try {
            return action.get();
        } catch (Exception e) {
            throttledWarn(e);
            return null;
        }
    }

    // 执行无返回值的 Redis 写入；返回是否执行成功（false=Redis 故障，调用方按场景降级）
    public static boolean run(StringRedisTemplate redis, Runnable action) {
        try {
            action.run();
            return true;
        } catch (Exception e) {
            throttledWarn(e);
            return false;
        }
    }

    // 限频告警（每 60s 至多一条）
    private static void throttledWarn(Exception e) {
        long now = System.currentTimeMillis();
        if (now - lastWarnAt > WARN_INTERVAL_MS) {
            lastWarnAt = now;
            // 只记异常消息，不落任何业务数据
            log.warn("Redis 不可用，相关能力降级: {}", e.getMessage());
        }
    }
}
