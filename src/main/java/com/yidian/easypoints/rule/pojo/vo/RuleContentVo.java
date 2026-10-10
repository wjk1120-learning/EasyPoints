package com.yidian.easypoints.rule.pojo.vo;

import lombok.Data;

import java.time.Instant;

// 当前生效规则内容（管理端文档契约单对象：{content, updatedAt, updatedBy}）
@Data
public class RuleContentVo {

    // 规则富文本 HTML（wangeditor 产出）
    private String content;

    // 最近更新时间
    private Instant updatedAt;

    // 最近更新人姓名
    private String updatedBy;
}
