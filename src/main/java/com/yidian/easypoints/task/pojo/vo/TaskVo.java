package com.yidian.easypoints.task.pojo.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 任务大厅行（员工端个人视角）：status 为 open/locked/本人领取记录状态，claimedByMe/claimable/title/statusText 为派生字段
@Data
@EqualsAndHashCode(callSuper = true)
public class TaskVo extends TaskEntity {

    // 当前员工是否已领取（查 task_claims，含已提交/已审核）
    private boolean claimedByMe;

    // 当前员工是否可领取（未领取 + 部门在范围内 + 未满员）
    private boolean claimable;

    // 不可领取原因（claimable=false 时：out_of_scope=不在可领取范围 / full=名额已满；可领取为 null）
    private String claimDisabledReason;

    // 有效领取数（占用名额口径=状态≠rejected；maxClaimers 非空时展示剩余名额用）
    private Integer claimedCount;

    // 状态中文（可领取/不在可领取范围/名额已满/进行中/待审核/已通过/已驳回）
    private String statusText;

    // 任务标题（小程序契约字段，=name）
    @JsonProperty("title")
    public String title() {
        return getName();
    }
}
