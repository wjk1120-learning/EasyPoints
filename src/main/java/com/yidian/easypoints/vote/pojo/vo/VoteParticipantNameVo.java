package com.yidian.easypoints.vote.pojo.vo;

import lombok.Data;

// 投票参与人行（管理端列表 participantIds/participantNames 批量组装用）
@Data
public class VoteParticipantNameVo {

    // 投票 ID
    private Long voteId;

    // 参与员工 ID
    private Long employeeId;

    // 参与员工姓名
    private String employeeName;
}
