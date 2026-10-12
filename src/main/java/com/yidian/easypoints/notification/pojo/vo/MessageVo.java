package com.yidian.easypoints.notification.pojo.vo;

import lombok.Data;

import java.time.Instant;

// 通知中心消息行（formatEmployeeMessage 富化后：title/summary/statusText 由服务端按 7.9 规则派生）
@Data
public class MessageVo {

    private Long id;

    // 消息类型（point_changed/order_status/appeal_result/task_review/application_review/vote_invitation）
    private String type;

    // 派发状态（pending/processing/mock_sent/failed）
    private String status;

    // 派发状态中文（待发送/发送中/已发送/发送失败）
    private String statusText;

    // 是否已读（read_at 非空）
    private boolean isRead;

    // 已读时间
    private Instant readAt;

    // 消息标题（按类型派生）
    private String title;

    // 消息摘要（按类型派生）
    private String summary;

    // 关联投票 ID（深链字段：payload 含 voteId 时带出——如 vote_invitation，前端点击直达投票详情；其余为 null）
    private Long voteId;

    private Instant createdAt;

    private Instant updatedAt;
}
