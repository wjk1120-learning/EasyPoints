package com.yidian.easypoints.notification.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.notification.service.BadgeService;
import com.yidian.easypoints.common.response.BaseResult;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

// 管理端角标（四类工单待办数 + 已看时间）
@RestController
@RequestMapping("/admin/badges")
@RequiredArgsConstructor
public class AdminBadgeController {

    private final BadgeService badgeService;

    // 四类待办数（部门管理员按辖内裁剪）
    @GetMapping
    public BaseResult<Map<String, Long>> badges(@CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(badgeService.getBadges(admin));
    }

    // 记录已看时间（keys 数组或单个 key；非法 key 忽略）
    @PostMapping("/mark-seen")
    public BaseResult<Map<String, Object>> markSeen(@CurrentAdmin AdminIdentity admin,
                                                    @RequestBody(required = false) MarkSeenDto dto) {
        return BaseResult.success(badgeService.markSeen(admin,
                dto == null ? null : dto.getKeys(), dto == null ? null : dto.getKey()));
    }

    // 已看入参（keys 与 key 二选一或混用）
    @Data
    public static class MarkSeenDto {

        // 批量键（appeals/orders/tasks/applications）
        private List<String> keys;

        // 单键
        private String key;
    }
}
