package com.yidian.easypoints.wecom.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// 企微通讯录拉取同步报告（部门/员工 新建与更新计数）
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContactPullReportVo {

    // 本次新建部门数
    private long departmentsCreated;

    // 本次更新部门数（名称或上级变化）
    private long departmentsUpdated;

    // 本次新建员工数
    private long employeesCreated;

    // 本次更新员工数（姓名或部门变化也算，含无变化的重复 upsert）
    private long employeesUpdated;
}
