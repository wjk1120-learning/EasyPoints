package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.system.service.ReportExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

// 兑换记录导出（管理端文档契约路由 /admin/orders.xlsx；/admin/reports/orders.xlsx 等价保留）
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminOrderExportController {

    private final ReportExportService reportExportService;

    // 导出 xlsx（定稿列：姓名/兑换商品/兑换时间；status/employeeId/时间开区间筛选，同订单列表口径）
    @GetMapping("/orders.xlsx")
    public void export(@CurrentAdmin AdminIdentity admin,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) Long employeeId,
                       @RequestParam(required = false) String createdAfter,
                       @RequestParam(required = false) String createdBefore,
                       HttpServletResponse response) {
        reportExportService.exportOrders(admin, status, employeeId,
                parseInstant(createdAfter), parseInstant(createdBefore), response);
    }

    // 时间参数解析（ISO-Z 或 yyyy-MM-dd HH:mm[:ss]；空串放行；非法值 400 而非 500）
    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return TimeUtil.parseInstant(value);
        } catch (Exception e) {
            throw BusinessException.badRequest("参数格式不合法");
        }
    }
}
