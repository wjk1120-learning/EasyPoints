package com.yidian.easypoints.application.pojo.vo;

import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 积分申请视图对象（管理端列表行：join employees 带出员工名、join admins 带出审核人姓名）
@Data
@EqualsAndHashCode(callSuper = true)
public class ApplicationVo extends PointApplicationEntity {

    // 员工姓名（join employees 带出）
    private String employeeName;

    // 审核人姓名（管理端文档契约字段；join admins 带出，未审核为 null）
    private String reviewedBy;
}
