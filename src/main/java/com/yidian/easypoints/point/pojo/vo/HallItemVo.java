package com.yidian.easypoints.point.pojo.vo;

import lombok.Data;

import java.time.Instant;

// 积分大厅行（join employees 带出员工名；仅 manual_adjustment/monthly_performance/reversal）
@Data
public class HallItemVo {

    private Long id;

    // 员工 ID
    private Long employeeId;

    // 员工姓名（join 带出）
    private String employeeName;

    // 实时积分变动
    private Integer pointsDelta;

    // 备注（完整展示）
    private String remark;

    // 操作人快照
    private String operatorName;

    // 业务发生时间
    private Instant occurredAt;

    // 来源类型
    private String sourceType;

    // 来源业务 ID
    private String sourceId;
}
