package com.yidian.easypoints.auth.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 刷新令牌白名单（refresh_tokens）：不透明随机串的 DB 白名单，可撤销；全库唯一允许物理 DELETE 的表
@Data
public class RefreshTokenEntity {

    private Long id;

    // 会话族：同一次登录旋转出的令牌链，泄露检测/撤销以族为单位
    private Long familyId;

    // 归属端（admin/employee，决定 subject_id 指向 admins 还是 employees）
    private String subjectType;

    // 管理员或员工 ID
    private Long subjectId;

    // SHA-256(刷新令牌明文)；明文绝不落库/落日志
    private String tokenHash;

    // 本族当前活跃 access 的 jti（登录/刷新旋转时更新）；撤族时据此写入 Redis 黑名单
    private String accessJti;

    // 过期时间（管理端 12h / 员工端 30d，签发时确定）
    private Instant expiresAt;

    // 旋转替代时间；非空后再被使用视为泄露 → 撤销全族
    private Instant replacedAt;

    // 登出/改密/离职/泄露联动撤销时间
    private Instant revokedAt;

    // 签发来源 IP
    private String createdIp;

    private Instant createdAt;
}
