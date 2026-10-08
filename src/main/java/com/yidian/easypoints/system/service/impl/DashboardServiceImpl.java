package com.yidian.easypoints.system.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.mapper.AppealMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.GiftMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.TaskMapper;
import com.yidian.easypoints.system.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 看板实现：员工数与四类待办按辖内裁剪；礼品数/任务数为全局口径（内容管理域不分部门）
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final EmployeeMapper employeeMapper;

    private final GiftMapper giftMapper;

    private final TaskMapper taskMapper;

    private final OrderMapper orderMapper;

    private final TaskClaimMapper taskClaimMapper;

    private final PointApplicationMapper pointApplicationMapper;

    private final AppealMapper appealMapper;

    private final RbacService rbacService;

    // 看板汇总
    @Override
    public Map<String, Object> summary(AdminIdentity admin) {
        List<Long> deptIds = rbacService.scopedDeptIds(admin);
        Map<String, Object> pending = new LinkedHashMap<>();
        pending.put("orders", orderMapper.countPendingReview(deptIds));
        pending.put("taskClaims", taskClaimMapper.countSubmitted(deptIds));
        pending.put("applications", pointApplicationMapper.countPending(deptIds));
        pending.put("appeals", appealMapper.countPending(deptIds));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("employeeCount", employeeMapper.countByScope(deptIds));
        summary.put("giftCount", giftMapper.countAll());
        summary.put("taskCount", taskMapper.countActive());
        summary.put("pending", pending);
        return summary;
    }
}
