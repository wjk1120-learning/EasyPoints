package com.yidian.easypoints.notification.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

// outbox worker 配置（easypoints.outbox）：认领批量/重试上限/超时回收窗口
@Data
@ConfigurationProperties("easypoints.outbox")
public class OutboxProperties {

    // 是否注册定时派发 worker（多实例部署靠 Redis 锁互斥 + 原子认领兜底）
    private boolean workerEnabled = false;

    // 派发轮询间隔（毫秒，fixedDelay）
    private long intervalMs = 5000;

    // 单轮认领批量上限
    private int batchSize = 50;

    // 派发失败重试上限（达到后置 failed）
    private int maxRetries = 3;

    // processing 超时回收窗口（秒）
    private int processingTimeoutSec = 60;
}
