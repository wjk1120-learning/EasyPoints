package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.system.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// 管理端工作台看板
@RestController
@RequestMapping("/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final DashboardService dashboardService;

    // 看板汇总（department_admin 按辖内裁剪待办与员工数）
    @GetMapping("/summary")
    public BaseResult<Map<String, Object>> summary(@CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(dashboardService.summary(admin));
    }
}
