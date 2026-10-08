package com.yidian.easypoints.system.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.point.pojo.vo.PointRecordReportVo;
import com.yidian.easypoints.common.response.PageResult;
import jakarta.servlet.http.HttpServletResponse;

// 报表导出：四类 Excel（辖内裁剪；统一 Bearer 鉴权，前端 fetch+blob 下载）
public interface ReportExportService {

    // 积分流水报表分页（JSON；行=PointRecord+employeeName+departmentId）
    PageResult<PointRecordReportVo> pointRecordsPage(AdminIdentity admin, String month, Long employeeId,
                                                     Integer page, Integer pageSize);

    // 积分流水导出（point-records-YYYY-MM-DD.xlsx）
    void exportPointRecords(AdminIdentity admin, String month, Long employeeId, HttpServletResponse response);

    // 员工导出（employees-YYYY-MM-DD.xlsx）
    void exportEmployees(AdminIdentity admin, HttpServletResponse response);

    // 订单导出（orders-YYYY-MM-DD.xlsx）
    void exportOrders(AdminIdentity admin, HttpServletResponse response);

    // 任务领取导出（task-claims-YYYY-MM-DD.xlsx）
    void exportTaskClaims(AdminIdentity admin, HttpServletResponse response);
}
