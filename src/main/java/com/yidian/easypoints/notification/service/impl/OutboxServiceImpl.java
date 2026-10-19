package com.yidian.easypoints.notification.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.WeComMessageChannel;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.notification.config.OutboxProperties;
import com.yidian.easypoints.notification.pojo.dto.OutboxAdminQuery;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.notification.service.OutboxService;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.wecom.service.WeComErrcodeHints;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// outbox 实现派发与运维：认领原子性（SKIP LOCKED + 状态条件更新）防多线程/多实例重复派发
// Redis 分布式锁只是避免多实例空转扫描，故障时靠原子认领兜底不阻塞派发
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxServiceImpl implements OutboxService {

    private final MessageOutboxMapper messageOutboxMapper;

    private final EmployeeMapper employeeMapper;

    private final OperationLogMapper operationLogMapper;

    private final WeComMessageChannel weComMessageChannel;

    private final RbacService rbacService;

    private final OutboxProperties props;

    // 派发一轮：回收超时 → 认领（退避到点的） → 逐条派发 → 按错误分类回写
    @Override
    @Transactional
    public DispatchReport dispatchOnce() {
        // 1. 超时回收（processing 卡死行回 pending）
        messageOutboxMapper.updateRecoverTimeouts(Instant.now().minusSeconds(props.getProcessingTimeoutSec()));
        // 2. 原子认领（本事务内 FOR UPDATE SKIP LOCKED，多实例安全；仅认领退避时间已到的 pending 行）
        List<Long> ids = messageOutboxMapper.selectClaimableIds(
                props.getTransientMaxRetries(), Instant.now(), props.getBatchSize());
        if (ids.isEmpty()) {
            return new DispatchReport(List.of(), List.of());
        }
        messageOutboxMapper.updateStatusProcessing(ids);
        List<MessageOutboxEntity> batch = messageOutboxMapper.selectByIds(ids);
        // 3. 逐条派发（结果含 errcode/errmsg；失败按分类走退避或停发，45009 限流中止本轮）
        List<MessageOutboxEntity> sent = new ArrayList<>();
        List<FailedItem> failed = new ArrayList<>();
        for (int i = 0; i < batch.size(); i++) {
            MessageOutboxEntity message = batch.get(i);
            if (props.getThrottleMs() > 0 && i > 0) {
                try {
                    Thread.sleep(props.getThrottleMs());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            WeComMessageChannel.SendResult result =
                    weComMessageChannel.send(message.getEmployeeId(), message.getType(), message.getPayload());
            if (result.ok()) {
                messageOutboxMapper.updateDispatchSuccess(message.getId());
                sent.add(message);
                continue;
            }
            String reason = WeComErrcodeHints.describe(result);
            messageOutboxMapper.updateDispatchFailure(message.getId(), nextStatus(result, message),
                    nextRetryAt(result, message), reason);
            failed.add(new FailedItem(message.getId(), reason));
            // 企微限流：剩余未派发行回 pending（退避时间不动），下轮再发，避免整批烧掉重试次数
            if (result.errcode() == 45009) {
                List<Long> remaining = batch.stream().skip(i + 1L).map(MessageOutboxEntity::getId).toList();
                if (!remaining.isEmpty()) {
                    messageOutboxMapper.updateStatusPendingBack(remaining);
                }
                break;
            }
        }
        return new DispatchReport(sent, failed);
    }

    // 失败回写状态：确定性类（81013 等）1 次即停等人工；瞬时类未达上限退避再试，达上限停发
    private String nextStatus(WeComMessageChannel.SendResult result, MessageOutboxEntity message) {
        if (!WeComErrcodeHints.isTransient(result.errcode())) {
            return "failed";
        }
        return message.getRetryCount() + 1 >= props.getTransientMaxRetries() ? "failed" : "pending";
    }

    // 瞬时类退避时间：第 n 次失败后延迟 backoffMinutes[n-1]（1min→5min→…→2h）；停发/确定性类为 null
    private Instant nextRetryAt(WeComMessageChannel.SendResult result, MessageOutboxEntity message) {
        if (!"pending".equals(nextStatus(result, message))) {
            return null;
        }
        List<Long> backoff = props.getBackoffMinutes();
        int index = Math.min(message.getRetryCount(), backoff.size() - 1);
        return Instant.now().plusSeconds(backoff.get(index) * 60);
    }

    // 管理端 outbox 分页
    @Override
    public PageResult<MessageOutboxEntity> adminPage(AdminIdentity admin, String status, String type,
                                                      Long employeeId, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        OutboxAdminQuery query = new OutboxAdminQuery();
        query.setStatus(status);
        query.setType(type);
        query.setEmployeeId(employeeId);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        return PageResult.of(messageOutboxMapper.countPageAdmin(query), messageOutboxMapper.selectPageAdmin(query));
    }

    // meta：类型计数 + worker 配置
    @Override
    public Map<String, Object> meta() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("processingTimeoutSec", props.getProcessingTimeoutSec());
        config.put("transientMaxRetries", props.getTransientMaxRetries());
        config.put("backoffMinutes", props.getBackoffMinutes());
        config.put("throttleMs", props.getThrottleMs());
        config.put("batchSize", props.getBatchSize());
        return Map.of("types", messageOutboxMapper.selectTypeCounts(), "config", config,
                "failed", messageOutboxMapper.countByStatus("failed"));
    }

    // 人工重试单条（仅辖内员工的消息）
    @Override
    public MessageOutboxEntity retryOne(AdminIdentity admin, long id) {
        MessageOutboxEntity message = messageOutboxMapper.selectById(id);
        if (message == null) {
            throw BusinessException.notFound("消息不存在");
        }
        EmployeeEntity employee = employeeMapper.selectById(message.getEmployeeId());
        rbacService.requireManageEmployee(admin, employee);
        messageOutboxMapper.updateRetryOne(id);
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("outbox.retried");
        log.setPayload(JsonUtil.toJson(Map.of("messageId", id, "type", message.getType())));
        operationLogMapper.insert(log);
        return messageOutboxMapper.selectById(id);
    }

    // 批量重试 failed（可选 type/employeeId；辖内裁剪）
    @Override
    public long retryFailed(AdminIdentity admin, String type, Long employeeId) {
        long count = messageOutboxMapper.updateRetryFailed(type, employeeId, rbacService.scopedDeptIds(admin));
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("outbox.retry_failed");
        log.setPayload(JsonUtil.toJson(Map.of("count", count, "type", type == null ? "" : type,
                "employeeId", employeeId == null ? 0 : employeeId)));
        operationLogMapper.insert(log);
        return count;
    }
}
