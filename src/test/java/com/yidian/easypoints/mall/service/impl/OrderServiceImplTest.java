package com.yidian.easypoints.mall.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.mall.pojo.dto.OrderStatusDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.GiftMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.service.PointsLedgerService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 兑换下单与退分单测：余额/库存/限兑守卫、扣实时积分、驳回退分恰好一次、通过全员广播/驳回仅本人
class OrderServiceImplTest {

    private final OrderMapper orderMapper = mock(OrderMapper.class);

    private final GiftMapper giftMapper = mock(GiftMapper.class);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final PointsLedgerService pointsLedgerService = mock(PointsLedgerService.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final MessageOutboxMapper messageOutboxMapper = mock(MessageOutboxMapper.class);

    private final RedisLockService redisLockService = mock(RedisLockService.class);

    private final RbacService rbacService = mock(RbacService.class);

    private final OrderServiceImpl service = new OrderServiceImpl(orderMapper, giftMapper, employeeMapper,
            pointsLedgerService, operationLogMapper, messageOutboxMapper, redisLockService, rbacService);

    private static EmployeeEntity employee(long id, int balance) {
        EmployeeEntity employee = new EmployeeEntity();
        employee.setId(id);
        employee.setName("张三");
        employee.setStatus("active");
        employee.setPointsBalance(balance);
        return employee;
    }

    private static GiftEntity gift(long id, int cost, int stock) {
        GiftEntity gift = new GiftEntity();
        gift.setId(id);
        gift.setName("保温杯");
        gift.setPointsCost(cost);
        gift.setStock(stock);
        gift.setStatus("active");
        return gift;
    }

    private void stubCreate(long employeeId, int balance, GiftEntity gift, int activeOrders) {
        when(redisLockService.tryAcquire(anyString(), anyLong())).thenReturn(true);
        when(employeeMapper.selectByIdForUpdate(employeeId)).thenReturn(employee(employeeId, balance));
        when(giftMapper.selectByIdForUpdate(gift.getId())).thenReturn(gift);
        when(orderMapper.countActiveByEmployeeAndGift(employeeId, gift.getId())).thenReturn(activeOrders);
    }

    @Test
    void create_rejectsInsufficientBalance_withoutSideEffects() {
        stubCreate(1L, 100, gift(5L, 200, 3), 0);
        BusinessException e = assertThrows(BusinessException.class, () -> service.create(1L, 5L));
        assertEquals(400, e.getHttpStatus());
        verify(giftMapper, never()).updateStock(any(), anyInt());
        verify(orderMapper, never()).insert(any());
        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void create_rejectsWhenLimitPerUserReached() {
        stubCreate(1L, 1000, gift(5L, 200, 3), 1);
        GiftEntity limited = gift(5L, 200, 3);
        limited.setLimitPerUser(1);
        when(giftMapper.selectByIdForUpdate(5L)).thenReturn(limited);
        assertThrows(BusinessException.class, () -> service.create(1L, 5L));
        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void create_decrementsStock_andPostsRealtimeOnly() {
        stubCreate(1L, 1000, gift(5L, 200, 3), 0);
        OrderEntity order = service.create(1L, 5L);

        assertEquals("pending_review", order.getStatus());
        assertEquals(200, order.getPointsCost());
        verify(giftMapper).updateStock(5L, 2);

        ArgumentCaptor<LedgerInput> input = ArgumentCaptor.forClass(LedgerInput.class);
        verify(pointsLedgerService).post(input.capture());
        assertEquals(-200, input.getValue().getPointsDelta());
        assertEquals("mall_order", input.getValue().getSourceType());
        assertEquals("系统", input.getValue().getOperatorName());
    }

    @Test
    void changeStatus_refundsExactlyOnce_andSecondRejectIsRejected() {
        OrderEntity pending = new OrderEntity();
        pending.setId(10L);
        pending.setEmployeeId(1L);
        pending.setGiftId(5L);
        pending.setGiftName("保温杯");
        pending.setPointsCost(200);
        pending.setStatus("pending_review");
        when(orderMapper.selectByIdForUpdate(10L)).thenReturn(pending);
        when(employeeMapper.selectByIdForUpdate(1L)).thenReturn(employee(1L, 800));
        when(giftMapper.selectByIdForUpdate(5L)).thenReturn(gift(5L, 200, 4));
        when(orderMapper.selectById(10L)).thenReturn(pending);
        AdminIdentity admin = new AdminIdentity(9L, "管理员", "super_admin", null);

        OrderStatusDto reject = new OrderStatusDto();
        reject.setStatus("rejected");
        reject.setRemark("缺货");
        service.changeStatus(admin, 10L, reject);
        // 锁序 employee → gift（与下单一致，防退分/下单 ABBA 死锁）
        InOrder locks = inOrder(employeeMapper, giftMapper);
        locks.verify(employeeMapper).selectByIdForUpdate(1L);
        locks.verify(giftMapper).selectByIdForUpdate(5L);
        verify(giftMapper).updateStock(5L, 5);
        ArgumentCaptor<LedgerInput> refund = ArgumentCaptor.forClass(LedgerInput.class);
        verify(pointsLedgerService, times(1)).post(refund.capture());
        assertEquals(200, refund.getValue().getPointsDelta());
        assertEquals("mall_order_refund", refund.getValue().getSourceType());
        // 驳回仅通知本人，不全员广播
        ArgumentCaptor<MessageOutboxEntity> rejectedNotice = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(1)).insert(rejectedNotice.capture());
        assertEquals("order_status", rejectedNotice.getValue().getType());

        // 终态后再点驳回：状态机拒绝，不再退分/回补
        OrderEntity rejected = new OrderEntity();
        rejected.setId(10L);
        rejected.setEmployeeId(1L);
        rejected.setGiftId(5L);
        rejected.setGiftName("保温杯");
        rejected.setPointsCost(200);
        rejected.setStatus("rejected");
        when(orderMapper.selectByIdForUpdate(10L)).thenReturn(rejected);
        assertThrows(BusinessException.class, () -> service.changeStatus(admin, 10L, reject));
        verify(giftMapper, times(1)).updateStock(any(), anyInt());
        verify(pointsLedgerService, times(1)).post(any());
    }

    @Test
    void changeStatus_allowsApprovalWithoutRemark() {
        OrderEntity pending = new OrderEntity();
        pending.setId(11L);
        pending.setEmployeeId(1L);
        pending.setGiftId(5L);
        pending.setGiftName("保温杯");
        pending.setPointsCost(200);
        pending.setStatus("pending_review");
        when(orderMapper.selectByIdForUpdate(11L)).thenReturn(pending);
        when(employeeMapper.selectByIdForUpdate(1L)).thenReturn(employee(1L, 800));
        when(orderMapper.selectById(11L)).thenReturn(pending);
        AdminIdentity admin = new AdminIdentity(9L, "管理员", "super_admin", List.of());

        OrderStatusDto approve = new OrderStatusDto();
        approve.setStatus("approved");
        service.changeStatus(admin, 11L, approve);
        verify(orderMapper).updateStatus(11L, "approved", null);
        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void changeStatus_approve_broadcastsToAllActive_besidesPersonalNotice() {
        OrderEntity pending = new OrderEntity();
        pending.setId(11L);
        pending.setEmployeeId(1L);
        pending.setGiftId(5L);
        pending.setGiftName("保温杯");
        pending.setPointsCost(200);
        pending.setStatus("pending_review");
        when(orderMapper.selectByIdForUpdate(11L)).thenReturn(pending);
        when(employeeMapper.selectByIdForUpdate(1L)).thenReturn(employee(1L, 800));
        when(orderMapper.selectById(11L)).thenReturn(pending);
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(1L, 2L, 3L));
        AdminIdentity admin = new AdminIdentity(9L, "管理员", "super_admin", List.of());

        OrderStatusDto approve = new OrderStatusDto();
        approve.setStatus("approved");
        service.changeStatus(admin, 11L, approve);

        // 1 条本人订单状态通知 + 3 条全员兑换动态
        ArgumentCaptor<MessageOutboxEntity> outbox = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(4)).insert(outbox.capture());
        List<MessageOutboxEntity> rows = outbox.getAllValues();
        assertEquals("order_status", rows.get(0).getType());
        assertEquals(1L, rows.get(0).getEmployeeId());
        for (int i = 1; i < rows.size(); i++) {
            assertEquals("order_approved", rows.get(i).getType());
            assertEquals("pending", rows.get(i).getStatus());
            assertTrue(rows.get(i).getPayload().contains("\"employeeName\":\"张三\""));
            assertTrue(rows.get(i).getPayload().contains("\"giftName\":\"保温杯\""));
            assertTrue(rows.get(i).getPayload().contains("\"pointsCost\":200"));
            assertTrue(rows.get(i).getPayload().contains("\"orderId\":11"));
            assertTrue(rows.get(i).getPayload().contains("\"giftId\":5"));
        }
    }
}
