package com.yidian.easypoints.mall.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.mall.pojo.dto.OrderAdminQuery;
import com.yidian.easypoints.mall.pojo.dto.OrderStatusDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.mall.pojo.vo.OrderVo;
import com.yidian.easypoints.common.response.PageResult;

import java.time.Instant;
import java.util.List;

// 兑换订单：下单（幂等+行锁+限兑）、我的订单、管理端分页、状态机流转（驳回/取消退分）
public interface OrderService {

    // 员工下单（前置幂等锁 10s；事务内锁 employee+gift 防超兑；仅扣实时积分）
    OrderEntity create(long employeeId, long giftId);

    // 我的订单（创建倒序；status 可选）
    List<OrderEntity> myList(long employeeId, String status);

    // 管理端订单分页（部门裁剪；status/employeeId/时间开区间 (after,before)）
    PageResult<OrderVo> adminPage(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                                  Instant createdBefore, Integer page, Integer pageSize);

    // 状态流转（状态机校验；rejected/cancelled 必填备注且触发退分+回补库存）
    OrderEntity changeStatus(AdminIdentity admin, long orderId, OrderStatusDto dto);
}
