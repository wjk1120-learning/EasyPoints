package com.yidian.easypoints.notification.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.mapper.AppealMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.notification.service.BadgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 角标实现：四类审核待办数 SQL 聚合 + 辖内裁剪（未读/mark-seen 语义已废弃，不再持久化已看时间）
@Service
@RequiredArgsConstructor
public class BadgeServiceImpl implements BadgeService {

    private final AppealMapper appealMapper;

    private final OrderMapper orderMapper;

    private final TaskClaimMapper taskClaimMapper;

    private final PointApplicationMapper pointApplicationMapper;

    private final RbacService rbacService;

    // 四类待审数（文档契约聚合键：审核中心各 Tab 待审口径，前端 1 次请求替代 4 次 pageSize=1 轮询）
    @Override
    public Map<String, Long> getBadges(AdminIdentity admin) {
        List<Long> deptIds = rbacService.scopedDeptIds(admin);
        Map<String, Long> badges = new LinkedHashMap<>();
        badges.put("exchangePending", orderMapper.countPendingReview(deptIds));
        badges.put("taskPending", taskClaimMapper.countSubmitted(deptIds));
        badges.put("applicationPending", pointApplicationMapper.countPending(deptIds));
        badges.put("appealPending", appealMapper.countPending(deptIds));
        return badges;
    }
}
