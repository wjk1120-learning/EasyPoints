package com.yidian.easypoints.system.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;

import java.util.Map;

// 工作台看板：员工/礼品/任务数 + 四类待办（department_admin 按辖内裁剪，礼品/任务为全局值）
public interface DashboardService {

    // 看板汇总 {employeeCount, giftCount, taskCount, pending:{orders, taskClaims, applications, appeals}}
    Map<String, Object> summary(AdminIdentity admin);
}
