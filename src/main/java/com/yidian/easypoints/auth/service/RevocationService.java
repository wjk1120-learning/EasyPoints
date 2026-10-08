package com.yidian.easypoints.auth.service;

import java.time.Duration;

// access 即时撤销（Redis）：jti 黑名单承接单令牌作废（登出/泄露拉黑）、ver 版本号承接按主体整体作废（改密/离职提版本）
// 版本 key 只 INCR 永不 DEL——DEL 会让 ver=0 的旧令牌复活
public interface RevocationService {

    // jti 写入黑名单（TTL=剩余有效期）；返回是否写入成功（登出场景失败必须报错防"假退出"）
    boolean blacklistAccess(String jti, Duration ttl);

    // 主体版本号 +1（其后签发的令牌携带新 ver；旧 ver 全部失效）
    void incrementVersion(String subjectType, long subjectId);

    // 读取主体当前版本号（key 不存在视为 0；Redis 故障按 0 降级——登录签发不依赖 Redis）
    long currentVersion(String subjectType, long subjectId);

    // 一次 MGET 完成的即时撤销校验结果（degraded=true 表示 Redis 故障，调用方按端降级）
    record RevocationCheck(boolean blacklisted, boolean staleVersion, boolean degraded) {}

    // 校验 access：黑名单命中 / ver 低于当前版本 / Redis 故障标记
    RevocationCheck checkAccess(String jti, String subjectType, long subjectId, long tokenVer);
}
