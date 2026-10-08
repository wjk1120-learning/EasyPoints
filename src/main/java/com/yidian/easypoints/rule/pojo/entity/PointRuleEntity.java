package com.yidian.easypoints.rule.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 积分规则（point_rules）：仅 published 对员工端可见；版本随内容保存递增
@Data
public class PointRuleEntity {

    private Long id;

    // 规则标题
    private String title;

    // 富文本 HTML 内容
    private String content;

    // 版本号（内容/标题变更即递增；publish 仅置 published 不递增）
    private Integer version;

    // 状态（draft/published）
    private String status;

    // 最近编辑管理员（审计快照，不建外键）
    private Long updatedBy;

    private Instant createdAt;

    private Instant updatedAt;
}
