package com.yidian.easypoints.notification.task;

import com.yidian.easypoints.auth.filter.RequestTraceFilter;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.notification.config.OutboxProperties;
import com.yidian.easypoints.notification.service.OutboxService;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// outbox 定时派发 worker：仅 worker-enabled 时注册
// 多实例以 Redis 锁互斥（easypoints:lock:outbox-worker）防空转扫描；Redis 故障（DEGRADED）靠原子认领兜底继续派发
// 每轮派发后写 wecom.messages_dispatched 日志（空轮不写，防刷屏）
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = "easypoints.outbox.worker-enabled", havingValue = "true")
public class OutboxWorkerTask {

    // worker 互斥锁 key
    private static final String LOCK_KEY = "easypoints:lock:outbox-worker";

    private final OutboxService outboxService;

    private final RedisLockService redisLockService;

    private final OperationLogMapper operationLogMapper;

    private final OutboxProperties props;

    // 派发一轮（fixedDelay=配置间隔，上一轮结束后起算；MDC 绑定任务标识，JSON 顶层 task 字段，finally 清理防线程池串号）
    @Scheduled(fixedDelayString = "${easypoints.outbox.interval-ms:5000}")
    public void dispatchRound() {
        MDC.put(RequestTraceFilter.MDC_TASK, "outbox派发");
        RedisLockService.LockResult lock = redisLockService.tryLock(LOCK_KEY, lockTtlSeconds());
        if (lock == RedisLockService.LockResult.CONFLICT) {
            // 他实例持有锁：本实例跳过本轮
            MDC.remove(RequestTraceFilter.MDC_TASK);
            return;
        }
        // DEGRADED（Redis 故障）时继续：原子认领本身防重复派发
        try {
            OutboxService.DispatchReport report = outboxService.dispatchOnce();
            if (report.sent().isEmpty() && report.failed().isEmpty()) {
                return;
            }
            OperationLogEntity log = new OperationLogEntity();
            log.setActorId("system");
            log.setAction("wecom.messages_dispatched");
            log.setPayload(JsonUtil.toJson(java.util.Map.of(
                    "sent", report.sent().size(), "failed", report.failed().size())));
            operationLogMapper.insert(log);
        } catch (Exception e) {
            // 派发轮次失败不中断调度，下轮继续（认领超时回收兜底）
            log.error("outbox 派发轮次异常: {}", e.getMessage());
        } finally {
            if (lock == RedisLockService.LockResult.ACQUIRED) {
                redisLockService.unlock(LOCK_KEY);
            }
            MDC.remove(RequestTraceFilter.MDC_TASK);
        }
    }

    // 锁 TTL：两倍轮询间隔（过期自愈，防持有者宕机后长时间互斥）
    private long lockTtlSeconds() {
        return Math.max(2, props.getIntervalMs() / 1000 * 2);
    }
}
