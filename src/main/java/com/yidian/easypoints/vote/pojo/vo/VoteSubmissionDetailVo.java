package com.yidian.easypoints.vote.pojo.vo;

import lombok.Data;

import java.time.Instant;

// 投票提交明细行（统计 details：join employees 带出姓名）
@Data
public class VoteSubmissionDetailVo {

    // 员工 ID
    private Long employeeId;

    // 员工姓名（join 带出）
    private String employeeName;

    // 所选选项 ID 数组 JSON 字符串
    private String optionIds;

    // 提交时间
    private Instant submittedAt;
}
