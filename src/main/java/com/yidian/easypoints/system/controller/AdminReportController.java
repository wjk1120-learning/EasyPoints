package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.point.pojo.vo.PointRecordReportVo;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.service.ReportExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

// 管理端报表：积分流水分页/导出 + 员工/订单/任务领取导出（筛选条件透传；统一 Bearer 鉴权，fetch+blob 下载）
@RestController
@RequestMapping("/admin/reports")
@RequiredArgsConstructor
public class AdminReportController {

    private final ReportExportService reportExportService;

    // 积分流水分页（month/employeeId 筛选；行带员工名/部门）
    @GetMapping("/point-records")
    public BaseResult<PageResult<PointRecordReportVo>> pointRecords(@CurrentAdmin AdminIdentity admin,
                                                                    @RequestParam(required = false) String month,
                                                                    @RequestParam(required = false) Long employeeId,
                                                                    @RequestParam(required = false) Integer page,
                                                                    @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(reportExportService.pointRecordsPage(admin, month, employeeId, page, pageSize));
    }

    // 积分流水导出（point-records-YYYY-MM-DD.xlsx；month/employeeId 筛选）
    @GetMapping("/point-records.xlsx")
    public void exportPointRecords(@CurrentAdmin AdminIdentity admin,
                                   @RequestParam(required = false) String month,
                                   @RequestParam(required = false) Long employeeId,
                                   HttpServletResponse response) {
        reportExportService.exportPointRecords(admin, month, employeeId, response);
    }

    // 员工导出（keyword/departmentId/status 筛选，同员工列表口径）
    @GetMapping("/employees.xlsx")
    public void exportEmployees(@CurrentAdmin AdminIdentity admin,
                                @RequestParam(required = false) String keyword,
                                @RequestParam(required = false) Long departmentId,
                                @RequestParam(required = false) String status,
                                HttpServletResponse response) {
        reportExportService.exportEmployees(admin, keyword, departmentId, status, response);
    }

    // 订单导出（status/employeeId/时间开区间 createdAfter/createdBefore 筛选，同订单列表口径）
    @GetMapping("/orders.xlsx")
    public void exportOrders(@CurrentAdmin AdminIdentity admin,
                             @RequestParam(required = false) String status,
                             @RequestParam(required = false) Long employeeId,
                             @RequestParam(required = false) String createdAfter,
                             @RequestParam(required = false) String createdBefore,
                             HttpServletResponse response) {
        reportExportService.exportOrders(admin, status, employeeId,
                parseInstant(createdAfter), parseInstant(createdBefore), response);
    }

    // 任务领取导出（status/employeeId/时间开区间 createdAfter/createdBefore 筛选，同领取列表口径）
    @GetMapping("/task-claims.xlsx")
    public void exportTaskClaims(@CurrentAdmin AdminIdentity admin,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(required = false) Long employeeId,
                                 @RequestParam(required = false) String createdAfter,
                                 @RequestParam(required = false) String createdBefore,
                                 HttpServletResponse response) {
        reportExportService.exportTaskClaims(admin, status, employeeId,
                parseInstant(createdAfter), parseInstant(createdBefore), response);
    }

    // ISO-8601 时间参数解析（空串放行；非法值 400 而非 500）
    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (Exception e) {
            throw BusinessException.badRequest("参数格式不合法");
        }
    }
}
