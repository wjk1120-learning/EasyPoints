package com.yidian.easypoints.point.pojo.vo;

import lombok.Data;

// 排行榜行（rank 由应用层按下标填充；points=对应维度积分，无冗余字段）
@Data
public class LeaderboardEntryVo {

    // 名次（1 起）
    private int rank;

    // 员工 ID
    private Long id;

    // 姓名
    private String name;

    // 部门名称
    private String departmentName;

    // 对应维度积分
    private Integer points;

    // 维度回显（realtime/cumulative）
    private String dimension;
}
