package com.yidian.easypoints.point.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 积分流水（point_records，append-only）：双维度 delta 显式落列，不靠 source_type 推导
// UPDATE/DELETE 被数据库触发器拦截（SIGNAL 45000）；纠错只允许新增 reversal 冲正流水
@Data
public class PointRecordEntity {

    private Long id;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 入账时员工直属部门快照（报表按此归组，调岗不改写历史；不建外键）
    private Long departmentId;

    // 对实时积分的影响（非零）
    private Integer pointsDelta;

    // 对实际积分的影响（兑换/退分为 0，其余同 points_delta，冲正取反）
    private Integer cumulativePointsDelta;

    // 展示类型（reward/penalty/performance/exchange/refund/reversal）
    private String type;

    // 业务来源（决定双维度矩阵：manual_adjustment/monthly_performance/task_reward/point_application/mall_order/mall_order_refund/reversal）
    private String sourceType;

    // 来源业务 ID（订单号/任务领取号/申请号/月份 YYYY-MM/原流水号）
    private String sourceId;

    // 操作管理员 ID（系统动作为 NULL）
    private Long operatorId;

    // 操作人快照（"系统"/管理员姓名；审计留档，不随人员异动变化）
    private String operatorName;

    // 备注（必填，创建后不可改）
    private String remark;

    // 冲正对象流水 ID（自关联；非冲正为 NULL）
    private Long reversalOfId;

    // 业务发生时间（月份归组依据 = 前 7 位 YYYY-MM）
    private Instant occurredAt;

    // 入库时间
    private Instant createdAt;
}
