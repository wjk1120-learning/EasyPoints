package com.yidian.easypoints.mall.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.service.UploadStorage;
import com.yidian.easypoints.mall.pojo.dto.GiftSaveDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.GiftMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 礼品编辑/库存调整/删除单测：编辑不覆盖库存（防与并发兑换丢失更新）、库存走相对增减且防负、
// 删除零订单才放行、上架全员广播
class GiftServiceImplTest {

    private final GiftMapper giftMapper = mock(GiftMapper.class);

    private final OrderMapper orderMapper = mock(OrderMapper.class);

    private final UploadStorage uploadStorage = mock(UploadStorage.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final MessageOutboxMapper messageOutboxMapper = mock(MessageOutboxMapper.class);

    private final RedisLockService redisLockService = mock(RedisLockService.class);

    private final GiftServiceImpl service = new GiftServiceImpl(giftMapper, orderMapper, uploadStorage,
            operationLogMapper, employeeMapper, messageOutboxMapper, redisLockService);

    private static final AdminIdentity ADMIN = new AdminIdentity(9L, "管理员", "super_admin", null);

    private static GiftEntity gift(long id, int stock) {
        GiftEntity gift = new GiftEntity();
        gift.setId(id);
        gift.setName("保温杯");
        gift.setPointsCost(200);
        gift.setStock(stock);
        gift.setStatus("active");
        return gift;
    }

    private static GiftSaveDto saveDto(Integer stock) {
        GiftSaveDto dto = new GiftSaveDto();
        dto.setName("保温杯");
        dto.setPointsCost(200);
        dto.setStock(stock);
        dto.setLimitPerUser(2);
        return dto;
    }

    @Test
    void update_ignoresDtoStock_keepsLoadedStock() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));
        service.update(5L, saveDto(999), ADMIN);

        ArgumentCaptor<GiftEntity> saved = ArgumentCaptor.forClass(GiftEntity.class);
        verify(giftMapper).update(saved.capture());
        assertEquals(10, saved.getValue().getStock());
        verify(giftMapper, never()).updateStock(any(), anyInt());
        verify(giftMapper, never()).adjustStock(any(), anyInt());
    }

    @Test
    void create_defaultsStockToZero_whenAbsent() {
        service.create(saveDto(null), ADMIN);

        ArgumentCaptor<GiftEntity> inserted = ArgumentCaptor.forClass(GiftEntity.class);
        verify(giftMapper).insert(inserted.capture());
        assertEquals(0, inserted.getValue().getStock());
    }

    @Test
    void create_savesTrimmedDescription() {
        GiftSaveDto dto = saveDto(null);
        dto.setDescription("  京东e卡，有效期一年  ");
        service.create(dto, ADMIN);

        ArgumentCaptor<GiftEntity> inserted = ArgumentCaptor.forClass(GiftEntity.class);
        verify(giftMapper).insert(inserted.capture());
        assertEquals("京东e卡，有效期一年", inserted.getValue().getDescription());
    }

    @Test
    void create_blankDescriptionStoredAsNull() {
        GiftSaveDto dto = saveDto(null);
        dto.setDescription("   ");
        service.create(dto, ADMIN);

        ArgumentCaptor<GiftEntity> inserted = ArgumentCaptor.forClass(GiftEntity.class);
        verify(giftMapper).insert(inserted.capture());
        assertNull(inserted.getValue().getDescription());
    }

    @Test
    void create_rejectsOverlongDescription() {
        GiftSaveDto dto = saveDto(null);
        dto.setDescription("a".repeat(501));
        assertEquals(400, assertThrows(BusinessException.class, () -> service.create(dto, ADMIN)).getHttpStatus());
        verify(giftMapper, never()).insert(any());
    }

    @Test
    void update_blankDescriptionClearsExistingOne() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));
        GiftSaveDto dto = saveDto(null);
        dto.setDescription("   ");
        service.update(5L, dto, ADMIN);

        ArgumentCaptor<GiftEntity> saved = ArgumentCaptor.forClass(GiftEntity.class);
        verify(giftMapper).update(saved.capture());
        assertNull(saved.getValue().getDescription());
    }

    @Test
    void adjustStock_rejectsNullOrZeroDelta() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.adjustStock(5L, 0, ADMIN)).getHttpStatus());
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.adjustStock(5L, null, ADMIN)).getHttpStatus());
        verify(giftMapper, never()).adjustStock(any(), anyInt());
    }

    @Test
    void adjustStock_rejectsWhenResultWouldBeNegative() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 3));
        when(giftMapper.adjustStock(5L, -5)).thenReturn(0);
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.adjustStock(5L, -5, ADMIN)).getHttpStatus());
    }

    @Test
    void adjustStock_appliesRelativeDelta() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 13));
        when(giftMapper.adjustStock(5L, 3)).thenReturn(1);

        GiftEntity result = service.adjustStock(5L, 3, ADMIN);

        verify(giftMapper).adjustStock(5L, 3);
        assertEquals(13, result.getStock());
    }

    @Test
    void create_rejectsDuplicateName_includingUnpublished() {
        when(giftMapper.countByName("保温杯", null)).thenReturn(1L);
        BusinessException e = assertThrows(BusinessException.class, () -> service.create(saveDto(null), ADMIN));
        assertEquals(400, e.getHttpStatus());
        assertEquals("礼品名称已存在（含已下架礼品）", e.getMessage());
        verify(giftMapper, never()).insert(any());
    }

    @Test
    void update_rejectsDuplicateName_ofOtherGift() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));
        when(giftMapper.countByName("保温杯", 5L)).thenReturn(1L);
        BusinessException e = assertThrows(BusinessException.class, () -> service.update(5L, saveDto(null), ADMIN));
        assertEquals("礼品名称已存在（含已下架礼品）", e.getMessage());
        verify(giftMapper, never()).update(any());
    }

    @Test
    void update_allowsKeepingOwnName() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));
        when(giftMapper.countByName("保温杯", 5L)).thenReturn(0L);

        service.update(5L, saveDto(null), ADMIN);

        verify(giftMapper).update(any());
    }

    @Test
    void page_withoutParams_returnsFullList() {
        when(giftMapper.countAll()).thenReturn(2L);
        when(giftMapper.selectAllPaged(null, null)).thenReturn(java.util.List.of(gift(1L, 5), gift(2L, 8)));

        PageResult<GiftEntity> result = service.page(null, null);

        assertEquals(2L, result.getTotal());
        assertEquals(2, result.getRows().size());
        verify(giftMapper).selectAllPaged(null, null);
    }

    @Test
    void page_withParams_appliesWindow() {
        when(giftMapper.countAll()).thenReturn(120L);
        when(giftMapper.selectAllPaged(50, 50)).thenReturn(java.util.List.of(gift(6L, 5)));

        PageResult<GiftEntity> result = service.page(2, 50);

        assertEquals(120L, result.getTotal());
        assertEquals(1, result.getRows().size());
        verify(giftMapper).selectAllPaged(50, 50);
    }

    @Test
    void publish_broadcastsToAllActiveEmployees() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));
        when(redisLockService.tryAcquire(anyString(), anyLong())).thenReturn(true);
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(1L, 2L, 3L));

        service.publish(5L, ADMIN);

        ArgumentCaptor<MessageOutboxEntity> outbox = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(3)).insert(outbox.capture());
        for (MessageOutboxEntity row : outbox.getAllValues()) {
            assertEquals("gift_published", row.getType());
            assertEquals("pending", row.getStatus());
            assertEquals(0, row.getRetryCount());
            assertTrue(row.getPayload().contains("\"giftId\":5"));
            assertTrue(row.getPayload().contains("\"giftName\":\"保温杯\""));
            assertTrue(row.getPayload().contains("\"pointsCost\":200"));
        }
    }

    @Test
    void publish_skipsBroadcast_whenIdemLockConflicts() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));
        when(redisLockService.tryAcquire(anyString(), anyLong())).thenReturn(false);

        service.publish(5L, ADMIN);

        // 双击第二轮：幂等锁冲突跳过广播，上架状态变更照常
        verify(messageOutboxMapper, never()).insert(any());
    }

    @Test
    void unpublish_doesNotBroadcast() {
        when(giftMapper.selectById(5L)).thenReturn(gift(5L, 10));

        service.unpublish(5L, ADMIN);

        verify(messageOutboxMapper, never()).insert(any());
    }

    @Test
    void delete_physicalDeletes_whenZeroOrders() {
        when(giftMapper.selectByIdForUpdate(5L)).thenReturn(gift(5L, 10));
        when(orderMapper.countByGiftId(5L)).thenReturn(0L);

        GiftEntity result = service.delete(5L, ADMIN);

        verify(giftMapper).deleteById(5L);
        assertEquals(5L, result.getId());
    }

    @Test
    void delete_rejects_whenHasAnyOrder() {
        when(giftMapper.selectByIdForUpdate(5L)).thenReturn(gift(5L, 10));
        when(orderMapper.countByGiftId(5L)).thenReturn(2L);

        BusinessException e = assertThrows(BusinessException.class, () -> service.delete(5L, ADMIN));

        assertEquals(400, e.getHttpStatus());
        assertEquals("该礼品已有历史兑换记录，仅可下架，不能删除", e.getMessage());
        verify(giftMapper, never()).deleteById(any());
    }

    @Test
    void delete_notFound() {
        when(giftMapper.selectByIdForUpdate(99L)).thenReturn(null);

        BusinessException e = assertThrows(BusinessException.class, () -> service.delete(99L, ADMIN));

        assertEquals(404, e.getHttpStatus());
        verify(giftMapper, never()).deleteById(any());
    }
}
