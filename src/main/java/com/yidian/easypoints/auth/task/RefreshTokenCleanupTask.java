package com.yidian.easypoints.auth.task;

import com.yidian.easypoints.auth.filter.RequestTraceFilter;
import com.yidian.easypoints.mapper.RefreshTokenMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

// 刷新令牌清理任务：每日 3:30 清理过期/已撤销行（错开 0 点业务高峰；refresh_tokens 全库唯一允许 DELETE 的表）
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupTask {

    // 保留时长：撤销/过期后再留 1 天便于排查
    private static final Duration RETENTION = Duration.ofDays(1);

    private final RefreshTokenMapper refreshTokenMapper;

    // 定时清理（cron：每日 3:30；MDC 绑定任务标识，JSON 顶层 task 字段，finally 清理防线程池串号）
    @Scheduled(cron = "0 30 3 * * ?")
    public void cleanup() {
        MDC.put(RequestTraceFilter.MDC_TASK, "刷新令牌清理");
        try {
            int removed = refreshTokenMapper.deleteExpiredAndRevoked(Instant.now().minus(RETENTION));
            if (removed > 0) {
                log.info("清理过期/已撤销刷新令牌 {} 行", removed);
            }
        } finally {
            MDC.remove(RequestTraceFilter.MDC_TASK);
        }
    }
}
