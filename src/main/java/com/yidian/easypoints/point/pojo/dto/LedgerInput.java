package com.yidian.easypoints.point.pojo.dto;

import lombok.Builder;
import lombok.Data;

// 台账入参（唯一入账口 PointsLedgerService 的完整上下文）
// cumulativePointsDelta 仅冲正时显式传入（双维度对原流水取反）；其余场景按 source_type 矩阵推导
@Data
@Builder
public class LedgerInput {

    // 员工 ID
    private long employeeId;

    // 实时积分变动（非零；type 为 reward/penalty 时按方向归一化）
    private int pointsDelta;

    // 显式类型（reward/penalty；可空，未显式时按正负推断）
    private String type;

    // 业务来源（PointSourceType code，必填）
    private String sourceType;

    // 来源业务 ID（订单号/任务领取号/申请号/月份/原流水号）
    private String sourceId;

    // 操作管理员 ID（系统动作为 null）
    private Long operatorId;

    // 操作人快照（"系统"/管理员姓名）
    private String operatorName;

    // 备注（必填；自动生成的备注由调用方按模板拼好传入）
    private String remark;

    // 冲正对象流水 ID（仅冲正）
    private Long reversalOfId;

    // 实际积分变动的显式覆盖（仅冲正使用：-原.cumulative_points_delta）
    private Integer cumulativePointsDelta;
}
