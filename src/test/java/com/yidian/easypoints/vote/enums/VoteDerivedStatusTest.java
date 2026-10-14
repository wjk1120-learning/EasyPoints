package com.yidian.easypoints.vote.enums;

import com.yidian.easypoints.vote.pojo.entity.VoteEntity;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

// 投票派生状态单测（未开始/进行中/已结束的时间窗口径）
class VoteDerivedStatusTest {

    // 构造投票（start=10:00，end=20:00）
    private VoteEntity vote(Instant closedAt) {
        VoteEntity vote = new VoteEntity();
        vote.setStartAt(Instant.parse("2026-09-30T10:00:00.000Z"));
        vote.setEndAt(Instant.parse("2026-09-30T20:00:00.000Z"));
        vote.setClosedAt(closedAt);
        return vote;
    }

    @Test
    void derive_shouldFollowTimeWindow() {
        // 未开始：now < start_at 且未关闭
        assertEquals(VoteDerivedStatus.PENDING,
                VoteDerivedStatus.derive(vote(null), Instant.parse("2026-09-30T09:59:59.000Z")));
        // 进行中：start ≤ now < end 且未关闭（边界含 start）
        assertEquals(VoteDerivedStatus.ACTIVE,
                VoteDerivedStatus.derive(vote(null), Instant.parse("2026-09-30T10:00:00.000Z")));
        assertEquals(VoteDerivedStatus.ACTIVE,
                VoteDerivedStatus.derive(vote(null), Instant.parse("2026-09-30T19:59:59.000Z")));
        // 已结束：now ≥ end 或已手动关闭（优先级最高）
        assertEquals(VoteDerivedStatus.CLOSED,
                VoteDerivedStatus.derive(vote(null), Instant.parse("2026-09-30T20:00:00.000Z")));
        assertEquals(VoteDerivedStatus.CLOSED,
                VoteDerivedStatus.derive(vote(Instant.parse("2026-09-30T11:00:00.000Z")),
                        Instant.parse("2026-09-30T11:30:00.000Z")));
    }

    @Test
    void docCode_shouldMapToAndFromContractValues() {
        // 文档契约取值互转（含内部历史值兼容）
        assertEquals("not_started", VoteDerivedStatus.PENDING.docCode());
        assertEquals("in_progress", VoteDerivedStatus.ACTIVE.docCode());
        assertEquals("ended", VoteDerivedStatus.CLOSED.docCode());
        assertEquals(VoteDerivedStatus.PENDING, VoteDerivedStatus.fromDocCode("not_started"));
        assertEquals(VoteDerivedStatus.ACTIVE, VoteDerivedStatus.fromDocCode("in_progress"));
        assertEquals(VoteDerivedStatus.CLOSED, VoteDerivedStatus.fromDocCode("ended"));
        // 兼容内部历史值
        assertEquals(VoteDerivedStatus.PENDING, VoteDerivedStatus.fromDocCode("pending"));
        assertEquals(VoteDerivedStatus.ACTIVE, VoteDerivedStatus.fromDocCode("active"));
        assertEquals(VoteDerivedStatus.CLOSED, VoteDerivedStatus.fromDocCode("closed"));
        assertEquals(null, VoteDerivedStatus.fromDocCode("bogus"));
        assertEquals(null, VoteDerivedStatus.fromDocCode(null));
    }
}
