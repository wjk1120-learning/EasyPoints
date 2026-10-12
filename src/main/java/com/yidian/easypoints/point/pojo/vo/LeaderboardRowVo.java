package com.yidian.easypoints.point.pojo.vo;

import lombok.Data;

// 排行榜行（SQL 带出双积分；rank 由应用层按下标填充，points=对应维度积分）
@Data
public class LeaderboardRowVo {

    // 员工 ID
    private Long id;

    // 姓名
    private String name;

    // 部门名称（join departments 带出）
    private String departmentName;

    // 对应维度积分（实时榜=points_balance / 实际榜=cumulative_points）
    private Integer points;

    // 可用积分（双积分字段，随行带出）
    private Integer pointsBalance;

    // 累计积分（双积分字段，随行带出）
    private Integer cumulativePoints;
}
