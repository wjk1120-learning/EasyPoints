package com.yidian.easypoints.point.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.pojo.dto.MonthlyBatchDto;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.service.PointsLedgerService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 冲正与月度批量单测：冲正守卫/双维度取反/唯一键并发兜底、批量备注回退与按员工排序入账
class PointAdminServiceImplTest {

    private final PointsLedgerService pointsLedgerService = mock(PointsLedgerService.class);

    private final RbacService rbacService = mock(RbacService.class);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final PointRecordMapper pointRecordMapper = mock(PointRecordMapper.class);

    private final PointAdminServiceImpl service =
            new PointAdminServiceImpl(pointsLedgerService, rbacService, employeeMapper, pointRecordMapper);

    private final AdminIdentity admin = new AdminIdentity(9L, "管理员", "super_admin", null);

    private static EmployeeEntity employee(long id) {
        EmployeeEntity employee = new EmployeeEntity();
        employee.setId(id);
        employee.setName("张三");
        employee.setStatus("active");
        return employee;
    }

    private static PointRecordEntity record(long id, int delta, int cumulativeDelta, String sourceType) {
        PointRecordEntity record = new PointRecordEntity();
        record.setId(id);
        record.setEmployeeId(1L);
        record.setPointsDelta(delta);
        record.setCumulativePointsDelta(cumulativeDelta);
        record.setSourceType(sourceType);
        return record;
    }

    private void stubReverseTarget(PointRecordEntity original, int existingReversals) {
        when(pointRecordMapper.selectById(original.getId())).thenReturn(original);
        when(pointRecordMapper.countReversalOf(original.getId())).thenReturn(existingReversals);
        when(employeeMapper.selectById(original.getEmployeeId())).thenReturn(employee(original.getEmployeeId()));
    }

    @Test
    void reverse_rejectsBlankRemark() {
        BusinessException e = assertThrows(BusinessException.class, () -> service.reverse(admin, 55L, "  "));
        assertEquals(400, e.getHttpStatus());
        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void reverse_rejectsMissingRecord_andReversalOfReversal_andDuplicate() {
        when(pointRecordMapper.selectById(404L)).thenReturn(null);
        assertEquals(404, assertThrows(BusinessException.class, () -> service.reverse(admin, 404L, "r")).getHttpStatus());

        stubReverseTarget(record(56L, 30, 30, "reversal"), 0);
        assertEquals(400, assertThrows(BusinessException.class, () -> service.reverse(admin, 56L, "r")).getHttpStatus());

        stubReverseTarget(record(55L, -30, -30, "manual_adjustment"), 1);
        assertEquals(400, assertThrows(BusinessException.class, () -> service.reverse(admin, 55L, "r")).getHttpStatus());
        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void reverse_negatesBothDimensions() {
        stubReverseTarget(record(55L, -30, -30, "manual_adjustment"), 0);
        when(pointsLedgerService.post(any())).thenReturn(new PointRecordEntity());
        service.reverse(admin, 55L, "录错了");

        ArgumentCaptor<LedgerInput> input = ArgumentCaptor.forClass(LedgerInput.class);
        verify(pointsLedgerService).post(input.capture());
        assertEquals(30, input.getValue().getPointsDelta());
        assertEquals(30, input.getValue().getCumulativePointsDelta());
        assertEquals("reversal", input.getValue().getSourceType());
        assertEquals(55L, input.getValue().getReversalOfId());
    }

    @Test
    void reverse_concurrentDuplicateMappedTo400_byUniqueKey() {
        stubReverseTarget(record(55L, -30, -30, "manual_adjustment"), 0);
        doThrow(new DuplicateKeyException("uk_pr_reversal")).when(pointsLedgerService).post(any());
        BusinessException e = assertThrows(BusinessException.class, () -> service.reverse(admin, 55L, "并发"));
        assertEquals(400, e.getHttpStatus());
        assertEquals("该积分流水已被冲正，不能重复冲正", e.getMessage());
    }

    @Test
    void monthlyBatch_validatesMonthAndRemarks() {
        MonthlyBatchDto dto = new MonthlyBatchDto();
        dto.setMonth("2026-13");
        dto.setItems(new ArrayList<>(List.of(item(1L, 5, null))));
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.monthlyBatch(admin, dto)).getHttpStatus());

        dto.setMonth("2026-09");
        dto.setBatchRemark(null);
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.monthlyBatch(admin, dto)).getHttpStatus());
        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void monthlyBatch_remarkFallsBackToBatch_andPostsInEmployeeIdOrder() {
        MonthlyBatchDto.Item first = item(2L, 10, null);
        MonthlyBatchDto.Item second = item(1L, 5, "单人备注");
        MonthlyBatchDto dto = new MonthlyBatchDto();
        dto.setMonth("2026-09");
        dto.setBatchRemark("统一批注");
        dto.setItems(new ArrayList<>(List.of(first, second)));
        when(employeeMapper.selectByIds(any())).thenReturn(List.of(employee(1L), employee(2L)));

        service.monthlyBatch(admin, dto);

        ArgumentCaptor<LedgerInput> inputs = ArgumentCaptor.forClass(LedgerInput.class);
        verify(pointsLedgerService, times(2)).post(inputs.capture());
        // 排序后按员工 1 → 2 入账；备注：单人备注优先，空则回退统一批注
        assertEquals(1L, inputs.getAllValues().get(0).getEmployeeId());
        assertEquals("单人备注", inputs.getAllValues().get(0).getRemark());
        assertEquals(2L, inputs.getAllValues().get(1).getEmployeeId());
        assertEquals("统一批注", inputs.getAllValues().get(1).getRemark());
        assertEquals("monthly_performance", inputs.getAllValues().get(0).getSourceType());
        assertEquals("2026-09", inputs.getAllValues().get(0).getSourceId());
    }

    private static MonthlyBatchDto.Item item(Long employeeId, Integer delta, String remark) {
        MonthlyBatchDto.Item item = new MonthlyBatchDto.Item();
        item.setEmployeeId(employeeId);
        item.setPointsDelta(delta);
        item.setRemark(remark);
        return item;
    }
}
