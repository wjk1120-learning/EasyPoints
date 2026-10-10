package com.yidian.easypoints.vote.enums;

import com.yidian.easypoints.vote.pojo.entity.VoteEntity;
import lombok.Getter;

import java.time.Instant;

// 投票派生状态（不落列，按 start_at/end_at/closed_at 与当前时间计算；无定时对账任务）
// 纯函数 derive 供编辑/提交前置校验与列表 SQL CASE 保持同一口径
// 对外（管理端文档契约）取值 not_started/in_progress/ended，由 docCode/fromDocCode 与内部值互转
@Getter
public enum VoteDerivedStatus {

    PENDING("pending", "未开始"),

    ACTIVE("active", "进行中"),

    CLOSED("closed", "已结束");

    // 内部口径值（SQL 筛选用）
    private final String code;

    // 中文展示
    private final String text;

    VoteDerivedStatus(String code, String text) {
        this.code = code;
        this.text = text;
    }

    // 派生口径：closed_at 非空或 now ≥ end_at → 已结束；now < start_at → 未开始；其余 → 进行中
    public static VoteDerivedStatus derive(VoteEntity vote, Instant now) {
        if (vote.getClosedAt() != null || !now.isBefore(vote.getEndAt())) {
            return CLOSED;
        }
        return now.isBefore(vote.getStartAt()) ? PENDING : ACTIVE;
    }

    // 管理端文档契约取值
    public String docCode() {
        return switch (this) {
            case PENDING -> "not_started";
            case ACTIVE -> "in_progress";
            case CLOSED -> "ended";
        };
    }

    // 文档契约取值 → 内部口径（兼容内部历史值 pending/active/closed 直传）
    public static VoteDerivedStatus fromDocCode(String docCode) {
        if (docCode == null || docCode.isBlank()) {
            return null;
        }
        return switch (docCode) {
            case "not_started", "pending" -> PENDING;
            case "in_progress", "active" -> ACTIVE;
            case "ended", "closed" -> CLOSED;
            default -> null;
        };
    }
}
