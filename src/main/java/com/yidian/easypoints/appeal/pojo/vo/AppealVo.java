package com.yidian.easypoints.appeal.pojo.vo;

import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 申诉视图对象（管理端列表行：员工名 join 带出；pointRecord 仅 point_record 目标附带，由服务层二次查询组装）
@Data
@EqualsAndHashCode(callSuper = true)
public class AppealVo extends AppealEntity {

    // 员工姓名（join employees 带出）
    private String employeeName;

    // 关联原积分流水 ID（管理端文档契约字段；仅 targetType=point_record 时=targetId，其余目标为 null）
    private Long pointRecordId;

    // 目标积分流水（仅 targetType=point_record 时非空，联表带出非冗余列）
    private PointRecordEntity pointRecord;

    // 被申诉原记录摘要（审核申诉的上下文：任务名/申请缘由/礼品名 + 成果或说明 + 当时审核备注）
    private TargetSummaryVo targetSummary;

    // 原记录摘要结构（四类目标统一口径）
    @Data
    public static class TargetSummaryVo {

        // 标题：任务名 / 申请缘由 / 礼品名 / 积分流水 #ID
        private String title;

        // 内容说明：提交成果 / 申请分值 / 兑换积分 / 流水备注
        private String content;

        // 当时审核备注（驳回理由）
        private String reviewRemark;
    }
}
