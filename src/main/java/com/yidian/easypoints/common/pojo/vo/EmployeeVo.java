package com.yidian.easypoints.common.pojo.vo;

import lombok.Data;

import java.time.Instant;

// 员工视图对象（列表/同步返回）：departmentName 由 SQL join 带出
@Data
public class EmployeeVo {

    private Long id;

    // 企业微信 UserId
    private String wecomUserId;

    // 姓名
    private String name;

    // 直属部门 ID
    private Long departmentId;

    // 部门名称（join departments 带出）
    private String departmentName;

    // 实时积分（可用余额）
    private Integer pointsBalance;

    // 实际积分（管理端文档契约字段 availablePoints，=pointsBalance：兑换/扣分扣减的当前可兑换余额）
    private Integer availablePoints;

    // 实际积分（终身累计荣誉分）
    private Integer cumulativePoints;

    // 在职状态（active/inactive）
    private String status;

    private Instant createdAt;
}
