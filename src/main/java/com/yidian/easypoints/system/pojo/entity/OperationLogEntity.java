package com.yidian.easypoints.system.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 操作日志（operation_logs，append-only 永久留存）：UPDATE/DELETE 被触发器拦截
@Data
public class OperationLogEntity {

    private Long id;

    // 操作者（管理员/员工数字 ID 或 "system"；员工发起的动作如兑换/申诉亦允许员工 ID）
    private String actorId;

    // 动作枚举（数据库设计 6.8 全量清单）
    private String action;

    // 动作详情 JSON 字符串（业务快照：订单对象、流水对象、变更前后状态等）
    private String payload;

    private Instant createdAt;
}
