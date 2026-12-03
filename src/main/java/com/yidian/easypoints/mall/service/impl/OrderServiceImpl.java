package com.yidian.easypoints.mall.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mall.enums.GiftStatus;
import com.yidian.easypoints.mall.enums.OrderStatus;
import com.yidian.easypoints.mall.pojo.dto.OrderAdminQuery;
import com.yidian.easypoints.mall.pojo.dto.OrderStatusDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.mall.pojo.vo.OrderVo;
import com.yidian.easypoints.mall.service.OrderService;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.GiftMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.service.PointsLedgerService;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

// 兑换订单实现：下单（幂等锁 + employee/gift 双行锁 + 仅扣实时积分）、状态机流转（退分同事务回补库存）
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderMapper orderMapper;

    private final GiftMapper giftMapper;

    private final EmployeeMapper employeeMapper;

    private final PointsLedgerService pointsLedgerService;

    private final OperationLogMapper operationLogMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    private final RedisLockService redisLockService;

    private final RbacService rbacService;

    // 员工下单：幂等锁 → 锁行 → 校验 → 扣库存 → 建单 → 台账入账（-实时，实际恒 0）
    @Override
    @Transactional
    public OrderEntity create(long employeeId, long giftId) {
        // 前置幂等锁：下单无唯一键可依，双击会穿透产生两笔订单；Redis 故障放行退化为现状
        if (!redisLockService.tryAcquire("easypoints:idem:order:" + employeeId + ":" + giftId, 10)) {
            throw BusinessException.badRequest("操作过于频繁，请勿重复提交");
        }
        // 锁序固定 employee → gift（与台账锁序一致防死锁）
        EmployeeEntity employee = employeeMapper.selectByIdForUpdate(employeeId);
        if (employee == null) {
            throw BusinessException.notFound("员工不存在");
        }
        GiftEntity gift = giftMapper.selectByIdForUpdate(giftId);
        if (gift == null || !GiftStatus.ACTIVE.getCode().equals(gift.getStatus())) {
            throw BusinessException.notFound("礼品不存在或已下架");
        }
        if (gift.getStock() <= 0) {
            throw BusinessException.badRequest("库存不足");
        }
        if (employee.getPointsBalance() < gift.getPointsCost()) {
            throw BusinessException.badRequest("积分余额不足");
        }
        // 单人限兑：统计未驳回/未取消订单
        if (gift.getLimitPerUser() != null
                && orderMapper.countActiveByEmployeeAndGift(employeeId, giftId) >= gift.getLimitPerUser()) {
            throw BusinessException.badRequest("超出单人限兑数量");
        }
        giftMapper.updateStock(gift.getId(), gift.getStock() - 1);
        OrderEntity order = new OrderEntity();
        order.setEmployeeId(employeeId);
        order.setGiftId(gift.getId());
        order.setGiftName(gift.getName());
        order.setPointsCost(gift.getPointsCost());
        order.setStatus(OrderStatus.PENDING_REVIEW.getCode());
        orderMapper.insert(order);
        // 兑换仅扣实时积分（矩阵：实际 delta 恒 0）；操作人=员工但流水 operator 记"系统"（员工动作非管理员操作）
        pointsLedgerService.post(LedgerInput.builder()
                .employeeId(employeeId)
                .pointsDelta(-gift.getPointsCost())
                .sourceType("mall_order")
                .sourceId(String.valueOf(order.getId()))
                .operatorName("系统")
                .remark("兑换礼品：" + gift.getName())
                .build());
        // 日志 actor=员工 ID（员工动作）
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(employeeId));
        log.setAction("order.created");
        log.setPayload(JsonUtil.toJson(Map.of("order", order, "employeeName", employee.getName())));
        operationLogMapper.insert(log);
        return order;
    }

    // 我的订单
    @Override
    public List<OrderEntity> myList(long employeeId, String status) {
        return orderMapper.selectByEmployee(employeeId, status);
    }

    // 管理端订单分页（辖内裁剪）
    @Override
    public PageResult<OrderVo> adminPage(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                                         Instant createdBefore, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        OrderAdminQuery query = new OrderAdminQuery();
        query.setStatus(status);
        query.setEmployeeId(employeeId);
        query.setCreatedAfter(createdAfter);
        query.setCreatedBefore(createdBefore);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        return PageResult.of(orderMapper.countPage(query), orderMapper.selectPage(query));
    }

    // 状态流转：锁员工行 → 状态机校验 → 退分分支（锁 gift → 回补 → 退分流水）→ 更新 → 日志 + 通知
    @Override
    @Transactional
    public OrderEntity changeStatus(AdminIdentity admin, long orderId, OrderStatusDto dto) {
        OrderEntity order = orderMapper.selectByIdForUpdate(orderId);
        if (order == null) {
            throw BusinessException.notFound("订单不存在");
        }
        // 锁序 order → employee → gift：员工行锁必须先于礼品行（与下单 E→G 一致，防退分/下单 ABBA 死锁）
        EmployeeEntity employee = employeeMapper.selectByIdForUpdate(order.getEmployeeId());
        rbacService.requireManageEmployee(admin, employee);
        OrderStatus target = OrderStatus.fromCode(dto == null ? null : dto.getStatus());
        if (target == null) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        String remark = dto.getRemark();
        // 驳回必填处理备注
        if (target.isRefund() && (remark == null || remark.isBlank())) {
            throw BusinessException.badRequest("处理备注不能为空");
        }
        OrderStatus current = OrderStatus.fromCode(order.getStatus());
        if (!current.canTransitionTo(target)) {
            throw BusinessException.badRequest(
                    "订单状态不能从 " + current.getText() + " 变更为 " + target.getText());
        }
        // 退分分支：待审核 → 驳回 → 同事务回补库存 + 退分流水（仅还实时积分）
        if (target.isRefund() && !current.isRefund()) {
            GiftEntity gift = giftMapper.selectByIdForUpdate(order.getGiftId());
            giftMapper.updateStock(gift.getId(), gift.getStock() + 1);
            pointsLedgerService.post(LedgerInput.builder()
                    .employeeId(order.getEmployeeId())
                    .pointsDelta(order.getPointsCost())
                    .sourceType("mall_order_refund")
                    .sourceId(String.valueOf(order.getId()))
                    .operatorId(admin.id())
                    .operatorName(admin.name())
                    .remark("订单驳回退回积分：" + order.getGiftName())
                    .build());
        }
        orderMapper.updateStatus(orderId, target.getCode(), remark);
        // Map.of 不接受 null 值：非驳回/取消路径 remark 可为空，统一归一化防 NPE
        String safeRemark = remark == null ? "" : remark;
        String safeEmployeeName = employee == null ? "" : employee.getName();
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("order.status_changed");
        log.setPayload(JsonUtil.toJson(Map.of(
                "orderId", orderId,
                "fromStatus", current.getText(),
                "toStatus", target.getText(),
                "giftName", order.getGiftName(),
                "employeeName", safeEmployeeName,
                "reviewRemark", safeRemark)));
        operationLogMapper.insert(log);
        MessageOutboxEntity outbox = new MessageOutboxEntity();
        outbox.setEmployeeId(order.getEmployeeId());
        outbox.setType("order_status");
        outbox.setPayload(JsonUtil.toJson(Map.of(
                "orderId", orderId,
                "giftName", order.getGiftName(),
                "pointsCost", order.getPointsCost(),
                "status", target.getCode(),
                "reviewRemark", safeRemark)));
        outbox.setStatus("pending");
        outbox.setRetryCount(0);
        messageOutboxMapper.insert(outbox);
        // 审核通过 → 全员广播兑换动态（公开兑换人姓名；与本人订单状态通知并存）
        if (OrderStatus.APPROVED == target) {
            broadcastAllActive("order_approved", Map.of(
                    "orderId", orderId,
                    "giftId", order.getGiftId(),
                    "giftName", order.getGiftName(),
                    "pointsCost", order.getPointsCost(),
                    "employeeName", safeEmployeeName));
        }
        return orderMapper.selectById(orderId);
    }

    // 全员广播：全体在职员工逐人入队 outbox（调用方事务内提交；派发由 outbox worker 异步进行）
    private void broadcastAllActive(String type, Map<String, Object> payload) {
        String json = JsonUtil.toJson(payload);
        for (Long employeeId : employeeMapper.selectActiveIds()) {
            MessageOutboxEntity outbox = new MessageOutboxEntity();
            outbox.setEmployeeId(employeeId);
            outbox.setType(type);
            outbox.setPayload(json);
            outbox.setStatus("pending");
            outbox.setRetryCount(0);
            messageOutboxMapper.insert(outbox);
        }
    }
}
