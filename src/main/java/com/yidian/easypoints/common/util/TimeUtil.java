package com.yidian.easypoints.common.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

// 业务时间口径（管理端文档契约）：展示与日历归组统一东八区，数据库存储仍为 UTC Instant
// yyyy-MM-dd HH:mm:ss 为定宽格式，字典序=时间序（since 游标字符串比较仍然成立）
// 工具类禁止实例化
public final class TimeUtil {

    // 业务时区（展示 / 月份归组 / 导出文件名日期）
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    // 时间点展示格式（文档全局约定）
    public static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(BUSINESS_ZONE);

    // 分钟级展示（投票开始/截止）
    public static final DateTimeFormatter MINUTE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(BUSINESS_ZONE);

    // 日期展示（任务截止日）
    public static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(BUSINESS_ZONE);

    // 月份归组键
    private static final DateTimeFormatter MONTH_KEY = DateTimeFormatter.ofPattern("yyyy-MM");

    private TimeUtil() {}

    // Instant → yyyy-MM-dd HH:mm:ss（null 透传）
    public static String formatDateTime(Instant value) {
        return value == null ? null : DATE_TIME.format(value);
    }

    // Instant → yyyy-MM-dd HH:mm
    public static String formatMinute(Instant value) {
        return value == null ? null : MINUTE.format(value);
    }

    // Instant → yyyy-MM-dd
    public static String formatDate(Instant value) {
        return value == null ? null : DATE.format(value);
    }

    // 宽容解析：ISO-8601（含 Z，兼容历史客户端）或 yyyy-MM-dd HH:mm[:ss] / yyyy-MM-dd（按业务时区）
    // 失败抛 IllegalArgumentException（调用方统一转 400）
    public static Instant parseInstant(String value) {
        String text = value.trim();
        try {
            return Instant.parse(text);
        } catch (Exception ignore) {
            // 落入业务格式解析
        }
        for (DateTimeFormatter formatter : new DateTimeFormatter[] {DATE_TIME, MINUTE, DATE}) {
            try {
                return formatter.parse(text, Instant::from);
            } catch (Exception ignore) {
                // 尝试下一格式
            }
        }
        throw new IllegalArgumentException("时间格式不合法: " + text);
    }

    // YYYY-MM → 当月 1 日 0 点（业务时区）；非法格式抛 IllegalArgumentException
    public static Instant monthStart(String month) {
        return LocalDate.parse(month.trim() + "-01").atStartOfDay(BUSINESS_ZONE).toInstant();
    }

    // YYYY-MM → 次月 1 日 0 点（业务时区，左闭右开区间上界）
    public static Instant monthEnd(String month) {
        return LocalDate.parse(month.trim() + "-01").plusMonths(1).atStartOfDay(BUSINESS_ZONE).toInstant();
    }

    // Instant → 归组月份键 yyyy-MM（业务时区；null 透传）
    public static String monthKey(Instant value) {
        return value == null ? null : value.atZone(BUSINESS_ZONE).format(MONTH_KEY);
    }
}
