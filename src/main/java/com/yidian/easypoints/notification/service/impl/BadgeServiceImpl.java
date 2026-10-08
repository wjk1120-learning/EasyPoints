package com.yidian.easypoints.notification.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.mapper.AdminSeenMapper;
import com.yidian.easypoints.mapper.AppealMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.notification.pojo.entity.AdminSeenEntity;
import com.yidian.easypoints.notification.service.BadgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 角标实现：四类待办数 SQL 聚合 + 辖内裁剪；已看时间 upsert
@Service
@RequiredArgsConstructor
public class BadgeServiceImpl implements BadgeService {

    // 合法角标键
    private static final Set<String> VALID_KEYS = Set.of("appeals", "orders", "tasks", "applications");

    private final AppealMapper appealMapper;

    private final OrderMapper orderMapper;

    private final TaskClaimMapper taskClaimMapper;

    private final PointApplicationMapper pointApplicationMapper;

    private final AdminSeenMapper adminSeenMapper;

    private final RbacService rbacService;

    // 四类待办数（申诉=两阶段待审合计、订单=pending_review、任务=submitted、申请=pending）
    @Override
    public Map<String, Long> getBadges(AdminIdentity admin) {
        List<Long> deptIds = rbacService.scopedDeptIds(admin);
        Map<String, Long> badges = new LinkedHashMap<>();
        badges.put("appealsUnread", appealMapper.countPending(deptIds));
        badges.put("ordersUnread", orderMapper.countPendingReview(deptIds));
        badges.put("tasksUnread", taskClaimMapper.countSubmitted(deptIds));
        badges.put("applicationsUnread", pointApplicationMapper.countPending(deptIds));
        return badges;
    }

    // 记录已看时间（非法 key 忽略；返回各 key 的 seenAt）
    @Override
    public Map<String, Object> markSeen(AdminIdentity admin, List<String> keys, String singleKey) {
        List<String> targets = new ArrayList<>();
        if (singleKey != null && !singleKey.isBlank()) {
            targets.add(singleKey.trim());
        }
        if (keys != null) {
            keys.stream().filter(k -> k != null && !k.isBlank()).map(String::trim).forEach(targets::add);
        }
        Instant now = Instant.now();
        Map<String, Object> seenAt = new LinkedHashMap<>();
        for (String key : targets.stream().distinct().toList()) {
            if (!VALID_KEYS.contains(key)) {
                // 非法 key 忽略（不报错）
                continue;
            }
            adminSeenMapper.upsert(admin.id(), key);
            seenAt.put(key, now);
        }
        return seenAt;
    }

    // 查询管理员已看时间（预留：红点增量比对）
    @SuppressWarnings("unused")
    private Map<String, Instant> loadSeen(long adminId) {
        Map<String, Instant> seenAt = new LinkedHashMap<>();
        for (AdminSeenEntity entity : adminSeenMapper.selectByAdminId(adminId)) {
            seenAt.put(entity.getBadgeKey(), entity.getSeenAt());
        }
        return seenAt;
    }
}
