package com.yidian.easypoints.vote.task;

import com.yidian.easypoints.auth.filter.RequestTraceFilter;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.vote.pojo.entity.VoteEntity;
import com.yidian.easypoints.mapper.VoteMapper;
import com.yidian.easypoints.mapper.VoteParticipantMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

// 投票到点通知任务：每分钟扫描 start_at ≤ now 且未通知且未关闭的投票
// 为每个参与人入队 vote_invitation（复用 outbox 链路，不新增独立消息通道）→ 回填 notified_at 防重复推送
@Slf4j
@Component
@RequiredArgsConstructor
public class VoteNotifyTask {

    // 单轮扫描批量上限（防极端量级下的长事务）
    private static final int SCAN_LIMIT = 100;

    private final VoteMapper voteMapper;

    private final VoteParticipantMapper voteParticipantMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    // 每分钟扫描（cron：分首；MDC 绑定任务标识，JSON 顶层 task 字段，finally 清理防线程池串号）
    @Scheduled(cron = "0 * * * * ?")
    @Transactional
    public void scan() {
        MDC.put(RequestTraceFilter.MDC_TASK, "投票到点通知");
        try {
            Instant now = Instant.now();
            for (VoteEntity vote : voteMapper.selectNotifyCandidates(now, SCAN_LIMIT)) {
                try {
                    for (Long employeeId : voteParticipantMapper.selectEmployeeIdsByVoteId(vote.getId())) {
                        MessageOutboxEntity outbox = new MessageOutboxEntity();
                        outbox.setEmployeeId(employeeId);
                        outbox.setType("vote_invitation");
                        outbox.setPayload(JsonUtil.toJson(Map.of(
                                "voteId", vote.getId(),
                                "title", vote.getTitle(),
                                "endAt", vote.getEndAt())));
                        outbox.setStatus("pending");
                        outbox.setRetryCount(0);
                        messageOutboxMapper.insert(outbox);
                    }
                    // 回填通知标记（同一事务：入队成功才标记，失败下轮重扫）
                    voteMapper.updateNotifiedAt(vote.getId(), now);
                } catch (Exception e) {
                    // 单个投票失败不影响其余投票的到点推送
                    log.error("投票 {} 到点通知入队失败: {}", vote.getId(), e.getMessage());
                }
            }
        } finally {
            MDC.remove(RequestTraceFilter.MDC_TASK);
        }
    }
}
