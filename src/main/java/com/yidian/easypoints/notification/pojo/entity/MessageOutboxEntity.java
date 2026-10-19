package com.yidian.easypoints.notification.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 消息 outbox（message_outbox，含通知中心已读）：派发走认领-派发-重试状态机
@Data
public class MessageOutboxEntity {

    private Long id;

    // 员工 ID（通知接收人）
    private Long employeeId;

    // 消息类型（point_changed/order_status/appeal_result/task_review/application_review/vote_invitation）
    private String type;

    // 消息体 JSON 字符串（各类型字段见数据库设计 4.14）
    private String payload;

    // 派发状态（pending/processing/sent/failed）
    private String status;

    // 派发失败计数（达上限置 failed）
    private Integer retryCount;

    // 最近一次派发失败原因（errcode+errmsg+人话提示；派发成功/人工重试时清空）
    private String failReason;

    // 员工端已读时间（通知中心）
    private Instant readAt;

    private Instant createdAt;

    private Instant updatedAt;
}
