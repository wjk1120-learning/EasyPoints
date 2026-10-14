package com.yidian.easypoints.point.service.impl;

import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 台账唯一入账口单测：守卫、归一化、双余额联动与 outbox 余额算术
class PointsLedgerServiceImplTest {

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final PointRecordMapper pointRecordMapper = mock(PointRecordMapper.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final MessageOutboxMapper messageOutboxMapper = mock(MessageOutboxMapper.class);

    private final PointsLedgerServiceImpl service =
            new PointsLedgerServiceImpl(employeeMapper, pointRecordMapper, operationLogMapper, messageOutboxMapper);

    private static EmployeeEntity employee(long id, int balance, int cumulative) {
        EmployeeEntity employee = new EmployeeEntity();
        employee.setId(id);
        employee.setName("张三");
        employee.setStatus("active");
        employee.setPointsBalance(balance);
        employee.setCumulativePoints(cumulative);
        return employee;
    }

    @Test
    void post_rejectsZeroDelta_withoutWriting() {
        BusinessException e = assertThrows(BusinessException.class, () -> service.post(LedgerInput.builder()
                .employeeId(1L).pointsDelta(0).sourceType("manual_adjustment").remark("r").build()));
        assertEquals(400, e.getHttpStatus());
        verify(pointRecordMapper, never()).insert(any());
    }

    @Test
    void post_rejectsBlankRemark_withoutWriting() {
        assertThrows(BusinessException.class, () -> service.post(LedgerInput.builder()
                .employeeId(1L).pointsDelta(5).sourceType("manual_adjustment").remark("  ").build()));
        verify(pointRecordMapper, never()).insert(any());
    }

    @Test
    void post_returns404_whenEmployeeMissing() {
        when(employeeMapper.selectByIdForUpdate(1L)).thenReturn(null);
        BusinessException e = assertThrows(BusinessException.class, () -> service.post(LedgerInput.builder()
                .employeeId(1L).pointsDelta(5).sourceType("manual_adjustment").remark("r").build()));
        assertEquals(404, e.getHttpStatus());
    }

    @Test
    void post_normalizesPenalty_updatesBalances_andEnqueuesPostBalances() {
        when(employeeMapper.selectByIdForUpdate(1L)).thenReturn(employee(1L, 100, 200));
        // 模拟 useGeneratedKeys 主键回填（真实 MyBatis 行为），outbox payload 需要 record.id
        doAnswer(invocation -> {
            invocation.getArgument(0, PointRecordEntity.class).setId(77L);
            return 1;
        }).when(pointRecordMapper).insert(any(PointRecordEntity.class));
        service.post(LedgerInput.builder()
                .employeeId(1L).pointsDelta(50).type("penalty").sourceType("manual_adjustment")
                .remark("  迟到扣分  ").build());

        ArgumentCaptor<PointRecordEntity> record = ArgumentCaptor.forClass(PointRecordEntity.class);
        verify(pointRecordMapper).insert(record.capture());
        assertEquals(-50, record.getValue().getPointsDelta());
        assertEquals(-50, record.getValue().getCumulativePointsDelta());
        assertEquals("penalty", record.getValue().getType());
        assertEquals("系统", record.getValue().getOperatorName());
        assertEquals("迟到扣分", record.getValue().getRemark());
        assertNotNull(record.getValue().getOccurredAt());

        verify(employeeMapper).updateBalances(1L, -50, -50);

        ArgumentCaptor<MessageOutboxEntity> outbox = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper).insert(outbox.capture());
        assertEquals("point_changed", outbox.getValue().getType());
        assertTrue(outbox.getValue().getPayload().contains("\"balance\":50"));
        assertTrue(outbox.getValue().getPayload().contains("\"cumulativeBalance\":150"));
    }
}
