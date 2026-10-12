package com.yidian.easypoints.notification.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.notification.service.BadgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// 管理端角标（四类审核待办数聚合；旧 mark-seen 已读接口随未读语义一并废弃下线）
@RestController
@RequestMapping("/admin/badges")
@RequiredArgsConstructor
public class AdminBadgeController {

    private final BadgeService badgeService;

    // 四类待审数 {exchangePending, taskPending, applicationPending, appealPending}（辖内裁剪）
    @GetMapping
    public BaseResult<Map<String, Long>> badges(@CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(badgeService.getBadges(admin));
    }
}
