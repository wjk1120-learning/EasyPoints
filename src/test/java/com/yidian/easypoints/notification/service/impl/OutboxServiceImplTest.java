package com.yidian.easypoints.notification.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.service.WeComMessageChannel;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.notification.config.OutboxProperties;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 派发失败分类单测：确定性 1 次即停 / 瞬时类指数退避 / 达上限停发 / 45009 限流中止本轮
class OutboxServiceImplTest {

    private final MessageOutboxMapper outboxMapper = mock(MessageOutboxMapper.class);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final WeComMessageChannel channel = mock(WeComMessageChannel.class);

    private final RbacService rbacService = mock(RbacService.class);

    private final OutboxProperties props = new OutboxProperties();

    private final OutboxServiceImpl service = new OutboxServiceImpl(
            outboxMapper, employeeMapper, operationLogMapper, channel, rbacService, props);

    private static MessageOutboxEntity message(long id, int retryCount) {
        MessageOutboxEntity message = new MessageOutboxEntity();
        message.setId(id);
        message.setEmployeeId(76L);
        message.setType("point_changed");
        message.setPayload("{}");
        message.setStatus("processing");
        message.setRetryCount(retryCount);
        return message;
    }

    // 仅 stub mapper 认领链路；channel.send 的返回由各测试自行设定（设置顺序在 claim 之后不受覆盖）
    private void claim(List<MessageOutboxEntity> batch) {
        when(outboxMapper.selectClaimableIds(eq(props.getTransientMaxRetries()), any(Instant.class), eq(props.getBatchSize())))
                .thenReturn(batch.stream().map(MessageOutboxEntity::getId).toList());
        when(outboxMapper.selectByIds(anyList())).thenReturn(batch);
    }

    @Test
    void determinateFailureStopsImmediately() {
        // 确定性失败（81013 不在可见范围）：第 1 次即置 failed、无退避时间，不再烧重试次数
        when(channel.send(anyLong(), anyString(), anyString()))
                .thenReturn(WeComMessageChannel.SendResult.fail(81013, "user all invalid"));
        claim(List.of(message(1L, 0)));
        service.dispatchOnce();

        ArgumentCaptor<String> status = ArgumentCaptor.forClass(String.class);
        verify(outboxMapper).updateDispatchFailure(eq(1L), status.capture(), nullable(Instant.class), anyString());
        assertEquals("failed", status.getValue());
    }

    @Test
    void transientFailureBacksOffBeforeRetry() {
        // 瞬时失败第 1 次：保持 pending，退避约 1 分钟（backoffMinutes[0]）
        when(channel.send(anyLong(), anyString(), anyString()))
                .thenReturn(WeComMessageChannel.SendResult.fail(-1, "timeout"));
        claim(List.of(message(1L, 0)));
        Instant before = Instant.now();
        service.dispatchOnce();

        ArgumentCaptor<Instant> retryAt = ArgumentCaptor.forClass(Instant.class);
        verify(outboxMapper).updateDispatchFailure(eq(1L), eq("pending"), retryAt.capture(), anyString());
        Instant expected = before.plusSeconds(props.getBackoffMinutes().get(0) * 60);
        assertTrue(retryAt.getValue().isAfter(before) && retryAt.getValue().isBefore(expected.plusSeconds(5)),
                "退避时间应在 now+1min 附近: " + retryAt.getValue());
    }

    @Test
    void transientFailureFailsAfterMaxRetries() {
        // 瞬时失败达上限（retry_count=5 时第 6 次失败）：置 failed 且无退避时间
        when(channel.send(anyLong(), anyString(), anyString()))
                .thenReturn(WeComMessageChannel.SendResult.fail(-1, "timeout"));
        claim(List.of(message(1L, 5)));
        service.dispatchOnce();

        verify(outboxMapper).updateDispatchFailure(eq(1L), eq("failed"), nullable(Instant.class), anyString());
    }

    @Test
    void rateLimitAbortsRestOfBatch() {
        // 45009 限流：当前消息按瞬时退避，剩余未派发行回 pending 且不再调用发送
        MessageOutboxEntity first = message(1L, 0);
        MessageOutboxEntity second = message(2L, 0);
        when(outboxMapper.selectClaimableIds(eq(props.getTransientMaxRetries()), any(Instant.class), eq(props.getBatchSize())))
                .thenReturn(List.of(1L, 2L));
        when(outboxMapper.selectByIds(anyList())).thenReturn(List.of(first, second));
        when(channel.send(anyLong(), anyString(), anyString()))
                .thenReturn(WeComMessageChannel.SendResult.fail(45009, "api freq out of limit"));

        service.dispatchOnce();

        verify(outboxMapper, never()).updateDispatchSuccess(any());
        verify(outboxMapper).updateDispatchFailure(eq(1L), eq("pending"), any(Instant.class), anyString());
        verify(outboxMapper).updateStatusPendingBack(List.of(2L));
        verify(channel, never()).send(eq(2L), anyString(), anyString());
    }

    @Test
    void successClearsFailureState() {
        when(channel.send(anyLong(), anyString(), anyString()))
                .thenReturn(WeComMessageChannel.SendResult.success());
        claim(List.of(message(1L, 2)));
        service.dispatchOnce();

        verify(outboxMapper).updateDispatchSuccess(1L);
        verify(outboxMapper, never()).updateDispatchFailure(any(), anyString(), nullable(Instant.class), anyString());
    }
}
