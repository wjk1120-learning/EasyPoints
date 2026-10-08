package com.yidian.easypoints.vote.pojo.dto;

import lombok.Data;

import java.time.Instant;

// 管理端投票分页查询条件（keyword 标题模糊 + 派生状态筛选）
@Data
public class VoteAdminQuery {

    // 标题模糊（LIKE）
    private String keyword;

    // 派生状态筛选（pending=未开始/active=进行中/closed=已结束；SQL CASE 口径计算，null=全部）
    private String derivedStatus;

    // 状态计算基准时间（服务层传入 now，保证单请求内口径一致）
    private Instant now;

    // 分页偏移（已规范化）
    private int offset;

    // 每页条数（已规范化）
    private int size;
}
