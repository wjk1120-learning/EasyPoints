package com.yidian.easypoints.system.pojo.vo;

import lombok.Data;

import java.time.Instant;
import java.util.Map;

// 操作日志富化行：actionText/actorText/businessSummary/traceId/resultText 为行内派生字段（前端 Logs 页直接消费）
@Data
public class OpLogVo {

    private Long id;

    // 操作者（管理员/员工数字 ID 或 "system"）
    private String actorId;

    // 动作枚举
    private String action;

    // 动作详情（反序列化为 JSON 对象输出）
    private Map<String, Object> payload;

    private Instant createdAt;

    // 动作中文（如：订单创建/积分加分/任务审核）
    private String actionText;

    // 操作者中文（系统 / 姓名 (ID)）
    private String actorText;

    // 业务摘要（按 action 生成中文关键要素）
    private String businessSummary;

    // 操作对象标签（按 action 提取，如 订单#12 / 礼品「保温杯」；文档契约字段）
    private String targetLabel;

    // 备注详情（从 payload 提取 remark/reviewRemark/resultRemark；文档契约字段）
    private String remark;

    // 链路标识（trace-{YYYYMMDD}-{业务键}，仅含 [a-zA-Z0-9_-]）
    private String traceId;

    // 处理结果（恒为 成功）
    private String resultText;
}
