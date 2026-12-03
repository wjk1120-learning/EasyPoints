package com.yidian.easypoints.task.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.TaskMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.task.pojo.dto.TaskSaveDto;
import com.yidian.easypoints.task.pojo.dto.TaskSubmitDto;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 任务域单测：截止日后提交拦截（文档契约）、deadline 入参映射当日末、新建默认下架
class TaskServiceImplTest {

    private static final AdminIdentity ADMIN = new AdminIdentity(3L, "管理员", "hr_admin", null);

    private final TaskMapper taskMapper = mock(TaskMapper.class);

    private final TaskClaimMapper taskClaimMapper = mock(TaskClaimMapper.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final MessageOutboxMapper messageOutboxMapper = mock(MessageOutboxMapper.class);

    private final TaskServiceImpl service =
            new TaskServiceImpl(taskMapper, taskClaimMapper, operationLogMapper, employeeMapper, messageOutboxMapper);

    private static TaskClaimEntity inProgressClaim() {
        TaskClaimEntity claim = new TaskClaimEntity();
        claim.setId(5L);
        claim.setTaskId(7L);
        claim.setEmployeeId(1L);
        claim.setStatus("in_progress");
        return claim;
    }

    private static TaskEntity taskWithUntil(Instant validUntil) {
        TaskEntity task = new TaskEntity();
        task.setId(7L);
        task.setName("月度之星评选");
        task.setRewardPoints(100);
        task.setStatus("published");
        task.setValidUntil(validUntil);
        return task;
    }

    @Test
    void submit_rejectsAfterDeadline() {
        when(taskClaimMapper.selectByIdAndEmployee(5L, 1L)).thenReturn(inProgressClaim());
        when(taskMapper.selectById(7L)).thenReturn(taskWithUntil(Instant.now().minusSeconds(3600)));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submit(1L, 5L, null));
        assertEquals(400, e.getHttpStatus());
        assertEquals("任务已过截止时间，不可提交成果", e.getMessage());
        verify(taskClaimMapper, never()).updateSubmit(any(), any(), any());
    }

    @Test
    void submit_allowsBeforeDeadline() {
        when(taskClaimMapper.selectByIdAndEmployee(5L, 1L)).thenReturn(inProgressClaim());
        when(taskMapper.selectById(7L)).thenReturn(taskWithUntil(Instant.now().plusSeconds(3600)));

        service.submit(1L, 5L, null);

        verify(taskClaimMapper).updateSubmit(any(), any(), any());
    }

    @Test
    void create_mapsDeadlineToValidUntilEndOfBusinessDay() {
        TaskSaveDto dto = new TaskSaveDto();
        dto.setName("月度之星评选");
        dto.setRewardPoints(100);
        dto.setDeadline("2026-10-20");

        service.create(dto, ADMIN);

        ArgumentCaptor<TaskEntity> saved = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).insert(saved.capture());
        // 当日 23:59:59（东八区）= UTC 15:59:59
        assertEquals(Instant.parse("2026-10-20T15:59:59Z"), saved.getValue().getValidUntil());
        // 文档契约：新建默认已下架
        assertEquals("unpublished", saved.getValue().getStatus());
        // 默认下架不广播
        verify(messageOutboxMapper, never()).insert(any());
    }

    @Test
    void publish_broadcastsToAllActiveEmployees() {
        when(taskMapper.selectById(7L)).thenReturn(taskWithUntil(Instant.now().plusSeconds(3600)));
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(1L, 2L, 3L));

        service.publish(7L, ADMIN);

        ArgumentCaptor<MessageOutboxEntity> outbox = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(3)).insert(outbox.capture());
        for (MessageOutboxEntity row : outbox.getAllValues()) {
            assertEquals("task_published", row.getType());
            assertEquals("pending", row.getStatus());
            assertEquals(0, row.getRetryCount());
            assertTrue(row.getPayload().contains("\"taskId\":7"));
            assertTrue(row.getPayload().contains("\"taskName\":\"月度之星评选\""));
            assertTrue(row.getPayload().contains("\"rewardPoints\":100"));
        }
    }

    @Test
    void create_withPublishedStatus_broadcasts() {
        TaskSaveDto dto = new TaskSaveDto();
        dto.setName("月度之星评选");
        dto.setRewardPoints(100);
        dto.setStatus("published");
        when(taskMapper.insert(any())).thenAnswer(invocation -> {
            // 模拟 useGeneratedKeys 回填主键
            invocation.getArgument(0, TaskEntity.class).setId(42L);
            return 1;
        });
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(1L, 2L));

        service.create(dto, ADMIN);

        ArgumentCaptor<MessageOutboxEntity> outbox = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(2)).insert(outbox.capture());
        for (MessageOutboxEntity row : outbox.getAllValues()) {
            assertEquals("task_published", row.getType());
            assertTrue(row.getPayload().contains("\"taskId\":42"));
        }
    }

    @Test
    void unpublish_doesNotBroadcast() {
        when(taskMapper.selectById(7L)).thenReturn(taskWithUntil(Instant.now().plusSeconds(3600)));

        service.unpublish(7L, ADMIN);

        verify(messageOutboxMapper, never()).insert(any());
    }

    @Test
    void miniappList_scopeAll_derivesPersonalStatus() {
        TaskEntity claimed = taskWithUntil(Instant.now().plusSeconds(3600));
        claimed.setId(7L);
        TaskEntity open = taskWithUntil(Instant.now().plusSeconds(3600));
        open.setId(8L);
        when(taskMapper.selectActiveInWindow(any(), anyInt(), anyInt())).thenReturn(List.of(claimed, open));
        when(taskMapper.countActiveInWindow(any())).thenReturn(2L);
        TaskClaimVo myClaim = new TaskClaimVo();
        myClaim.setId(88L);
        myClaim.setTaskId(7L);
        myClaim.setEmployeeId(1L);
        myClaim.setStatus("pending_review");
        when(taskClaimMapper.selectByEmployeeAndTaskIds(eq(1L), anyList())).thenReturn(List.of(myClaim));

        var result = service.miniappList(1L, "all", 1, 50);

        assertEquals(2, result.getRows().size());
        assertEquals("pending_review", result.getRows().get(0).getStatus());
        assertEquals("待审核", result.getRows().get(0).getStatusText());
        assertTrue(result.getRows().get(0).isClaimedByMe());
        assertEquals("open", result.getRows().get(1).getStatus());
        assertEquals("可领取", result.getRows().get(1).getStatusText());
        assertFalse(result.getRows().get(1).isClaimedByMe());
        // title 输出 = name（小程序契约字段）
        assertEquals("月度之星评选", result.getRows().get(0).title());
    }

    @Test
    void submitByTask_requiresNonBlankContent() {
        TaskSubmitDto dto = new TaskSubmitDto();

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitByTask(1L, 7L, dto));
        assertEquals(400, e.getHttpStatus());
        assertEquals("成果说明不能为空", e.getMessage());
    }

    @Test
    void submitByTask_rejectsWithoutClaim() {
        TaskSubmitDto dto = new TaskSubmitDto();
        dto.setContent("完成调研纪要");
        when(taskClaimMapper.selectByTaskAndEmployee(7L, 1L)).thenReturn(null);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.submitByTask(1L, 7L, dto));
        assertEquals(400, e.getHttpStatus());
        assertEquals("请先领取该任务再提交成果", e.getMessage());
    }

    @Test
    void submitByTask_submitsAndReturnsTaskRow() {
        TaskSubmitDto dto = new TaskSubmitDto();
        dto.setContent("完成调研纪要");
        TaskClaimEntity claim = inProgressClaim();
        when(taskClaimMapper.selectByTaskAndEmployee(7L, 1L)).thenReturn(claim);
        when(taskMapper.selectById(7L)).thenReturn(taskWithUntil(Instant.now().plusSeconds(3600)));
        TaskClaimEntity updated = inProgressClaim();
        updated.setStatus("pending_review");
        updated.setSubmittedText("完成调研纪要");
        when(taskClaimMapper.selectById(5L)).thenReturn(updated);

        var taskRow = service.submitByTask(1L, 7L, dto);

        verify(taskClaimMapper).updateSubmit(eq(5L), eq("完成调研纪要"), any());
        assertEquals("pending_review", taskRow.getStatus());
        assertEquals("待审核", taskRow.getStatusText());
        assertTrue(taskRow.isClaimedByMe());
    }
}
