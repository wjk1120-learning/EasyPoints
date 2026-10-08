package com.yidian.easypoints.notification.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 管理端角标已读（admin_seen）：红点 = 四类待办数 > 已看时间之后的增量
@Data
public class AdminSeenEntity {

    // 管理员 ID（联合主键）
    private Long adminId;

    // 角标键（appeals/orders/tasks/applications，联合主键）
    private String badgeKey;

    // 最近一次查看该类工单列表的时间
    private Instant seenAt;

    private Instant updatedAt;
}
