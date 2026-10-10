package com.yidian.easypoints.system.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.point.pojo.vo.PointRecordReportVo;
import com.yidian.easypoints.common.response.PageResult;
import jakarta.servlet.http.HttpServletResponse;

import java.time.Instant;

// 报表导出：四类 Excel（筛选条件 + 辖内裁剪；统一 Bearer 鉴权，前端 fetch+blob 下载）
public interface ReportExportService {

    // 积分流水报表分页（JSON；行=PointRecord+employeeName+departmentId）
    PageResult<PointRecordReportVo> pointRecordsPage(AdminIdentity admin, String month, Long employeeId,
                                                     Integer page, Integer pageSize);

    // 积分流水导出（point-records-YYYY-MM-DD.xlsx；month/employeeId 筛选）
    void exportPointRecords(AdminIdentity admin, String month, Long employeeId, HttpServletResponse response);

    // 员工导出（employees-YYYY-MM-DD.xlsx；keyword/departmentId/status 筛选）
    void exportEmployees(AdminIdentity admin, String keyword, Long departmentId, String status,
                         HttpServletResponse response);

    // 全员积分汇总导出（points-summary-YYYY-MM-DD.xlsx；文档契约：无参数；列 姓名/可用积分/累计积分）
    void exportPointsSummary(AdminIdentity admin, HttpServletResponse response);

    // 兑换记录导出（orders.xlsx 定稿口径：姓名/兑换商品/兑换时间；status/employeeId/时间开区间筛选）
    void exportOrders(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                      Instant createdBefore, HttpServletResponse response);

    // 任务审核记录导出（定稿口径：任务领取人/状态/任务名称/任务成果；status/employeeId/时间开区间筛选）
    void exportTaskClaims(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                          Instant createdBefore, HttpServletResponse response);
}
