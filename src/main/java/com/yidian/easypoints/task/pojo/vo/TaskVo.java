package com.yidian.easypoints.task.pojo.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 任务大厅行（员工端个人视角）：status 为 open/本人领取记录状态，claimedByMe/title/statusText 为派生字段
@Data
@EqualsAndHashCode(callSuper = true)
public class TaskVo extends TaskEntity {

    // 当前员工是否已领取（查 task_claims，含已提交/已审核）
    private boolean claimedByMe;

    // 状态中文（可领取/进行中/待审核/已通过/已驳回；随个人视角状态回填）
    private String statusText;

    // 任务标题（小程序契约字段，=name）
    @JsonProperty("title")
    public String title() {
        return getName();
    }
}
