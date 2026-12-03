package com.yidian.easypoints.notification.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

// outbox worker 配置（easypoints.outbox）：认领批量/瞬时类退避/条间节流/超时回收窗口
@Data
@ConfigurationProperties("easypoints.outbox")
public class OutboxProperties {

    // 是否注册定时派发 worker（多实例部署靠 Redis 锁互斥 + 原子认领兜底）
    private boolean workerEnabled = false;

    // 派发轮询间隔（毫秒，fixedDelay）
    private long intervalMs = 5000;

    // 单轮认领批量上限
    private int batchSize = 50;

    // 瞬时类失败最大尝试次数（网络异常/限流/token 失效等；达到后置 failed）。
    // 认领口径统一用它（宽上限）；确定性失败（如 81013）在失败回写时 1 次即置 failed，不会再被认领
    private int transientMaxRetries = 6;

    // 瞬时类指数退避序列（分钟；第 n 次失败后延迟 backoffMinutes[n-1] 再试，长度 ≥ transientMaxRetries-1）
    private List<Long> backoffMinutes = List.of(1L, 5L, 15L, 30L, 60L, 120L);

    // 单轮派发条间节流（毫秒，防触发企微频控；0=关闭）
    private long throttleMs = 100;

    // processing 超时回收窗口（秒）
    private int processingTimeoutSec = 60;
}
