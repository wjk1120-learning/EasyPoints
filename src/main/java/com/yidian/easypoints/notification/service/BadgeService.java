package com.yidian.easypoints.notification.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;

import java.util.List;
import java.util.Map;

// 管理端角标：四类工单待办数（部门管理员按辖内裁剪）+ 已看时间记录
// 红点 = 待办数 > admin_seen.seen_at 之后的增量（列表查询配合 createdAfter 支撑）
public interface BadgeService {

    // 四类待办数 {appealsUnread, ordersUnread, tasksUnread, applicationsUnread}
    Map<String, Long> getBadges(AdminIdentity admin);

    // 记录已看时间（keys 支持数组或单 key；非法 key 忽略；返回 {key: seenAt}）
    Map<String, Object> markSeen(AdminIdentity admin, List<String> keys, String singleKey);
}
