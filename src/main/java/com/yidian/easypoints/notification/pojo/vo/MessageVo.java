package com.yidian.easypoints.notification.pojo.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.Instant;

// 通知中心消息行（formatEmployeeMessage 富化后：title/summary/statusText 由服务端按 7.9 规则派生）
@Data
public class MessageVo {

    private Long id;

    // 消息类型（point_changed/order_status/appeal_result/task_review/application_review/vote_invitation/rule_update）
    private String type;

    // 派发状态（pending/processing/sent/failed）
    private String status;

    // 派发状态中文（待发送/发送中/已发送/发送失败）
    private String statusText;

    // 是否已读（read_at 非空；字段名 read 与 Lombok 生成的 isRead()/setRead() 归并为同一属性，
    // 再由 @JsonProperty 锚定序列化名为契约 10.1 的 isRead——若字段直接叫 isRead，Jackson 3 会把 getter 的 read 与字段拆成两个属性同时输出）
    @JsonProperty("isRead")
    private boolean read;

    // 已读时间
    private Instant readAt;

    // 消息标题（按类型派生）
    private String title;

    // 消息摘要（按类型派生）
    private String summary;

    // 关联投票 ID（深链字段：payload 含 voteId 时带出——如 vote_invitation，前端点击直达投票详情；其余为 null）
    private Long voteId;

    // 深链业务 ID（与 voteId 同规则：payload 含对应数值时带出，前端消息详情直达申诉表单/对应页面；缺省 null）
    private Long pointRecordId;

    private Long orderId;

    private Long claimId;

    private Long applicationId;

    // 关联规则 ID（深链字段：payload 含 ruleId 时带出——如 rule_update，前端点击可去规则中心；其余为 null）
    private Long ruleId;

    private Instant createdAt;

    private Instant updatedAt;
}
