package com.yidian.easypoints.point.util;

// 台账规则纯函数：type 归一化 + source_type 双维度矩阵 + 展示类型推断
// 权威口径见数据库设计 5.2（矩阵）与 6.8；本类无状态，单测直接覆盖
// 工具类禁止实例化
public final class LedgerPolicyUtil {

    private LedgerPolicyUtil() {}

    // 实时变动归一化：reward 取绝对值、penalty 取负绝对值；未显式给 type 时按原值（正负即方向）
    public static int normalizeDelta(String explicitType, int pointsDelta) {
        if ("reward".equals(explicitType)) {
            return Math.abs(pointsDelta);
        }
        if ("penalty".equals(explicitType)) {
            return -Math.abs(pointsDelta);
        }
        return pointsDelta;
    }

    // source_type → 实际积分矩阵：兑换链路（下单/退分）恒为 0 不触碰实际积分；其余双维度同动
    // 冲正不适用本矩阵（两维度均由调用方按原流水显式取反传入）
    public static int cumulativeDelta(String sourceType, int pointsDelta) {
        return switch (sourceType) {
            case "mall_order", "mall_order_refund" -> 0;
            default -> pointsDelta;
        };
    }

    // 展示类型（type 列）推断：显式 reward/penalty 优先；其余按 source_type 映射
    public static String deriveType(String explicitType, String sourceType, int normalizedDelta) {
        if ("reward".equals(explicitType) || "penalty".equals(explicitType)) {
            return explicitType;
        }
        return switch (sourceType) {
            case "monthly_performance" -> "performance";
            case "task_reward", "point_application" -> "reward";
            case "mall_order" -> "exchange";
            case "mall_order_refund" -> "refund";
            case "reversal" -> "reversal";
            // manual_adjustment 未显式给 type：按正负推断
            default -> normalizedDelta > 0 ? "reward" : "penalty";
        };
    }
}
