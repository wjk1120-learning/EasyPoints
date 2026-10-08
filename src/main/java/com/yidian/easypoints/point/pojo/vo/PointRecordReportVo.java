package com.yidian.easypoints.point.pojo.vo;

import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 管理端积分流水报表行（PointRecord + employeeName + departmentId，join 带出）
@Data
@EqualsAndHashCode(callSuper = true)
public class PointRecordReportVo extends PointRecordEntity {

    // 员工姓名（join employees 带出）
    private String employeeName;

    // 员工直属部门 ID（join employees 带出）
    private Long departmentId;
}
