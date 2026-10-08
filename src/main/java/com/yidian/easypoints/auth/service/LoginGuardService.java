package com.yidian.easypoints.auth.service;

// 登录防爆破：按 username+IP 失败计数（Redis INCR+EXPIRE，多实例共享），超阈值锁定
// 锁定期间文案不变（账号或密码错误），不泄露锁定状态；Redis 故障放行退化
public interface LoginGuardService {

    // 是否已锁定（达到失败阈值）
    boolean isLocked(String username, String ip);

    // 记录一次失败（首条失败时设置锁定窗口 TTL）
    void recordFailure(String username, String ip);

    // 登录成功清零计数
    void clear(String username, String ip);
}
