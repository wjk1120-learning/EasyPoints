package com.yidian.easypoints.notification.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;

import java.util.Map;

// 管理端角标：四类审核工单待办数聚合（部门管理员按辖内裁剪）
// 前端契约（2026-10-10 调整）：侧边栏徽标 = 四类待审合计；旧「未读数 + mark-seen 已读」语义已废弃
public interface BadgeService {

    // 四类待审数 {exchangePending, taskPending, applicationPending, appealPending}
    Map<String, Long> getBadges(AdminIdentity admin);
}
