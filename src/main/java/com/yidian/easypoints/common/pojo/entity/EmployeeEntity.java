package com.yidian.easypoints.common.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 员工（employees）：双积分余额载体；余额无独立修改路径，只随积分流水在同一事务内更新（恒等式见数据库设计 5.3）
@Data
public class EmployeeEntity {

    private Long id;

    // 企业微信 UserId（免登换员工的外部键，唯一）
    private String wecomUserId;

    // 姓名
    private String name;

    // 直属部门（关联 departments.id；权限判定按此列）
    private Long departmentId;

    // 实时积分（可用余额：兑换消耗、扣分扣减）
    private Integer pointsBalance;

    // 实际积分（终身累计荣誉分：兑换不消耗，仅管理员扣分可减少）
    private Integer cumulativePoints;

    // 在职状态（active=在职 / inactive=离职：登录拒绝、榜单过滤）
    private String status;

    private Instant createdAt;

    // 随每次入账的余额更新而变（即最近积分变动时间）
    private Instant updatedAt;
}
