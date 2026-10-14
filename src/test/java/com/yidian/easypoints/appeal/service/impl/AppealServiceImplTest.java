package com.yidian.easypoints.appeal.service.impl;

import com.yidian.easypoints.appeal.enums.AppealTargetType;
import com.yidian.easypoints.appeal.pojo.dto.AppealReviewDto;
import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.appeal.pojo.vo.AppealVo;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.mapper.AppealMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.service.PointsLedgerService;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 申诉一级审核单测（文档契约三态）：通过扣分流水自动补分、已冲正/非扣分跳过、重复审核 400
class AppealServiceImplTest {

    private static final AdminIdentity ADMIN = new AdminIdentity(3L, "人事管理员", "hr_admin", null);

    private final AppealMapper appealMapper = mock(AppealMapper.class);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final PointRecordMapper pointRecordMapper = mock(PointRecordMapper.class);

    private final TaskClaimMapper taskClaimMapper = mock(TaskClaimMapper.class);

    private final OrderMapper orderMapper = mock(OrderMapper.class);

    private final PointApplicationMapper pointApplicationMapper = mock(PointApplicationMapper.class);

    private final PointsLedgerService pointsLedgerService = mock(PointsLedgerService.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final MessageOutboxMapper messageOutboxMapper = mock(MessageOutboxMapper.class);

    private final RbacService rbacService = mock(RbacService.class);

    private final AppealServiceImpl service = new AppealServiceImpl(appealMapper, employeeMapper, pointRecordMapper,
            taskClaimMapper, orderMapper, pointApplicationMapper, pointsLedgerService, operationLogMapper,
            messageOutboxMapper, rbacService);

    // 待审申诉（point_record 目标）
    private static AppealEntity pendingAppeal(long targetId) {
        AppealEntity appeal = new AppealEntity();
        appeal.setId(9L);
        appeal.setTargetType(AppealTargetType.POINT_RECORD.getCode());
        appeal.setTargetId(targetId);
        appeal.setEmployeeId(66L);
        appeal.setReason("扣分有误");
        appeal.setStatus("pending_review");
        return appeal;
    }

    private static AppealReviewDto reviewDto(String status) {
        AppealReviewDto dto = new AppealReviewDto();
        dto.setStatus(status);
        dto.setResultRemark("核对属实");
        return dto;
    }

    // 员工实体桩
    private static EmployeeEntity employee() {
        EmployeeEntity entity = new EmployeeEntity();
        entity.setId(66L);
        entity.setName("张三");
        return entity;
    }

    @Test
    void review_approvedPenaltyRecord_postsCompensationLedger() {
        AppealEntity appeal = pendingAppeal(100L);
        when(appealMapper.selectByIdForUpdate(9L)).thenReturn(appeal);
        when(appealMapper.selectById(9L)).thenReturn(appeal);
        PointRecordEntity record = new PointRecordEntity();
        record.setId(100L);
        record.setEmployeeId(66L);
        record.setPointsDelta(-50);
        when(pointRecordMapper.selectById(100L)).thenReturn(record);
        when(pointRecordMapper.countReversalOf(100L)).thenReturn(0);
        when(employeeMapper.selectById(66L)).thenReturn(employee());

        service.review(ADMIN, 9L, reviewDto("approved"));

        verify(appealMapper).updateReview(9L, "approved", ADMIN.id(), "核对属实");
        ArgumentCaptor<LedgerInput> ledger = ArgumentCaptor.forClass(LedgerInput.class);
        verify(pointsLedgerService).post(ledger.capture());
        assertEquals(50, ledger.getValue().getPointsDelta());
        assertEquals("appeal_compensation", ledger.getValue().getSourceType());
        assertEquals("9", ledger.getValue().getSourceId());
    }

    @Test
    void review_approvedReversedRecord_skipsCompensation() {
        AppealEntity appeal = pendingAppeal(100L);
        when(appealMapper.selectByIdForUpdate(9L)).thenReturn(appeal);
        when(appealMapper.selectById(9L)).thenReturn(appeal);
        PointRecordEntity record = new PointRecordEntity();
        record.setId(100L);
        record.setEmployeeId(66L);
        record.setPointsDelta(-50);
        when(pointRecordMapper.selectById(100L)).thenReturn(record);
        when(pointRecordMapper.countReversalOf(100L)).thenReturn(1);
        when(employeeMapper.selectById(66L)).thenReturn(employee());

        service.review(ADMIN, 9L, reviewDto("approved"));

        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void review_approvedRewardRecord_skipsCompensation() {
        AppealEntity appeal = pendingAppeal(101L);
        when(appealMapper.selectByIdForUpdate(9L)).thenReturn(appeal);
        when(appealMapper.selectById(9L)).thenReturn(appeal);
        PointRecordEntity record = new PointRecordEntity();
        record.setId(101L);
        record.setEmployeeId(66L);
        record.setPointsDelta(30);
        when(pointRecordMapper.selectById(101L)).thenReturn(record);
        when(employeeMapper.selectById(66L)).thenReturn(employee());

        service.review(ADMIN, 9L, reviewDto("approved"));

        verify(pointsLedgerService, never()).post(any());
    }

    @Test
    void review_rejected_neverPostsLedger() {
        when(appealMapper.selectByIdForUpdate(9L)).thenReturn(pendingAppeal(100L));
        when(appealMapper.selectById(9L)).thenReturn(pendingAppeal(100L));
        when(employeeMapper.selectById(66L)).thenReturn(employee());

        service.review(ADMIN, 9L, reviewDto("rejected"));

        verify(appealMapper).updateReview(9L, "rejected", ADMIN.id(), "核对属实");
        verify(pointsLedgerService, never()).post(any());
        verify(messageOutboxMapper).insert(any());
    }

    @Test
    void review_alreadyProcessed_rejectsWith400() {
        AppealEntity appeal = pendingAppeal(100L);
        appeal.setStatus("approved");
        when(appealMapper.selectByIdForUpdate(9L)).thenReturn(appeal);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.review(ADMIN, 9L, reviewDto("rejected")));
        assertEquals(400, e.getHttpStatus());
        assertEquals("该申诉已处理完毕", e.getMessage());
    }

    @Test
    void review_blankRemark_rejectsWith400() {
        AppealReviewDto dto = reviewDto("approved");
        dto.setResultRemark("  ");
        BusinessException e = assertThrows(BusinessException.class, () -> service.review(ADMIN, 9L, dto));
        assertEquals(400, e.getHttpStatus());
        verify(appealMapper, never()).updateReview(any(), any(), any(), any());
    }

    @Test
    void adminPage_buildsTargetSummaryForAllFourTargetTypes() {
        AppealVo recordAppeal = appealVo("point_record", 100L);
        AppealVo claimAppeal = appealVo("task_claim", 88L);
        AppealVo orderAppeal = appealVo("order", 5001L);
        AppealVo applicationAppeal = appealVo("point_application", 31L);
        when(appealMapper.selectPage(any())).thenReturn(List.of(recordAppeal, claimAppeal, orderAppeal, applicationAppeal));
        when(appealMapper.countPage(any())).thenReturn(4L);
        when(rbacService.scopedDeptIds(ADMIN)).thenReturn(null);

        PointRecordEntity record = new PointRecordEntity();
        record.setId(100L);
        record.setRemark("季度违纪扣分");
        recordAppeal.setPointRecord(record);
        when(pointRecordMapper.selectByIds(anyList())).thenReturn(List.of(record));

        TaskClaimVo claim = new TaskClaimVo();
        claim.setId(88L);
        claim.setTaskId(7L);
        claim.setTaskName("月度之星评选");
        claim.setSubmittedText("完成评选材料整理");
        claim.setReviewRemark("材料不完整");
        when(taskClaimMapper.selectVoByIds(anyList())).thenReturn(List.of(claim));

        OrderEntity order = new OrderEntity();
        order.setId(5001L);
        order.setGiftName("京东购物卡 100 元");
        order.setPointsCost(1000);
        order.setReviewRemark("礼品缺货");
        when(orderMapper.selectByIds(anyList())).thenReturn(List.of(order));

        PointApplicationEntity application = new PointApplicationEntity();
        application.setId(31L);
        application.setDescription("完成跨部门支持");
        application.setPoints(50);
        application.setReviewRemark("佐证不足");
        when(pointApplicationMapper.selectByIds(anyList())).thenReturn(List.of(application));

        PageResult<AppealVo> result = service.adminPage(ADMIN, null, null, null, 1, 50);

        assertEquals(4, result.getRows().size());
        AppealVo.TargetSummaryVo recordSummary = result.getRows().get(0).getTargetSummary();
        assertEquals("积分流水 #100", recordSummary.getTitle());
        assertEquals("季度违纪扣分", recordSummary.getContent());
        assertNull(recordSummary.getReviewRemark());
        AppealVo.TargetSummaryVo claimSummary = result.getRows().get(1).getTargetSummary();
        assertEquals("月度之星评选", claimSummary.getTitle());
        assertEquals("完成评选材料整理", claimSummary.getContent());
        assertEquals("材料不完整", claimSummary.getReviewRemark());
        AppealVo.TargetSummaryVo orderSummary = result.getRows().get(2).getTargetSummary();
        assertEquals("京东购物卡 100 元", orderSummary.getTitle());
        assertEquals("兑换积分 1000 分", orderSummary.getContent());
        assertEquals("礼品缺货", orderSummary.getReviewRemark());
        AppealVo.TargetSummaryVo applicationSummary = result.getRows().get(3).getTargetSummary();
        assertEquals("完成跨部门支持", applicationSummary.getTitle());
        assertEquals("申请分值 50 分", applicationSummary.getContent());
        assertEquals("佐证不足", applicationSummary.getReviewRemark());
        // pointRecordId 仅 point_record 目标填充
        assertEquals(100L, result.getRows().get(0).getPointRecordId());
        assertNull(result.getRows().get(1).getPointRecordId());
    }

    // 申诉列表行桩
    private static AppealVo appealVo(String targetType, long targetId) {
        AppealVo vo = new AppealVo();
        vo.setId(targetId);
        vo.setTargetType(targetType);
        vo.setTargetId(targetId);
        vo.setEmployeeId(66L);
        vo.setReason("扣分/驳回有误");
        vo.setStatus("pending_review");
        vo.setCreatedAt(Instant.now());
        vo.setUpdatedAt(Instant.now());
        return vo;
    }
}
