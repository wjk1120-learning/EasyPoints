package com.yidian.easypoints.wecom.service;

// 企微 access_token 缓存服务：缓存至过期（≈2h，提前 300s 失效）；多实例 Redis 共享
// gettoken 获取以 Redis 锁互斥，防多实例并发刷新互踢
public interface WeComTokenService {

    // 取可用 access_token（缓存优先）；未配置/获取失败返回 null（调用方按 mock 降级）
    String accessToken();
}
