package com.yidian.easypoints.mall.pojo.vo;

import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 订单视图对象（管理端列表行：join employees 带出员工名，方便审核中心定位申请人）
@Data
@EqualsAndHashCode(callSuper = true)
public class OrderVo extends OrderEntity {

    // 员工姓名（join employees 带出）
    private String employeeName;
}
