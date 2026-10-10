package com.yidian.easypoints.system.service.impl;

import com.alibaba.excel.EasyExcel;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.dto.EmployeePageQuery;
import com.yidian.easypoints.common.pojo.entity.DepartmentEntity;
import com.yidian.easypoints.common.pojo.vo.EmployeeVo;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.mapper.DepartmentMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mall.pojo.dto.OrderAdminQuery;
import com.yidian.easypoints.mall.pojo.vo.OrderVo;
import com.yidian.easypoints.point.pojo.dto.AdminReportQuery;
import com.yidian.easypoints.point.pojo.vo.PointRecordReportVo;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.vo.EmployeeExportRow;
import com.yidian.easypoints.system.pojo.vo.OrderExportRow;
import com.yidian.easypoints.system.pojo.vo.PointRecordExportRow;
import com.yidian.easypoints.system.pojo.vo.PointsSummaryExportRow;
import com.yidian.easypoints.system.pojo.vo.TaskClaimExportRow;
import com.yidian.easypoints.system.service.ReportExportService;
import com.yidian.easypoints.task.enums.ClaimStatus;
import com.yidian.easypoints.task.pojo.dto.TaskClaimAdminQuery;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 报表导出实现：全量行查询在 SQL 完成（筛选条件 + 辖内裁剪）；部门名批量映射；xlsx 流式写出
@Service
@RequiredArgsConstructor
public class ReportExportServiceImpl implements ReportExportService {

    private final PointRecordMapper pointRecordMapper;

    private final EmployeeMapper employeeMapper;

    private final OrderMapper orderMapper;

    private final TaskClaimMapper taskClaimMapper;

    private final DepartmentMapper departmentMapper;

    private final RbacService rbacService;

    // 积分流水报表分页
    @Override
    public PageResult<PointRecordReportVo> pointRecordsPage(AdminIdentity admin, String month, Long employeeId,
                                                            Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        AdminReportQuery query = buildPointQuery(admin, month, employeeId);
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        return PageResult.of(pointRecordMapper.countAdminReport(query), pointRecordMapper.selectAdminReportPage(query));
    }

    // 积分流水导出（表头顺序固定）
    @Override
    public void exportPointRecords(AdminIdentity admin, String month, Long employeeId, HttpServletResponse response) {
        AdminReportQuery query = buildPointQuery(admin, month, employeeId);
        List<PointRecordReportVo> rows = pointRecordMapper.selectAdminReportAll(query);
        Map<Long, String> deptNames = loadDeptNames(rows.stream().map(PointRecordReportVo::getDepartmentId).toList());
        List<PointRecordExportRow> exportRows = rows.stream().map(row -> {
            PointRecordExportRow export = new PointRecordExportRow();
            export.setEmployeeName(row.getEmployeeName());
            export.setDepartmentName(deptNames.getOrDefault(row.getDepartmentId(), ""));
            export.setPointsDelta(row.getPointsDelta());
            export.setCumulativePointsDelta(row.getCumulativePointsDelta());
            export.setType(row.getType());
            export.setOperatorName(row.getOperatorName());
            export.setOccurredAt(TimeUtil.formatDateTime(row.getOccurredAt()));
            export.setRemark(row.getRemark());
            export.setSourceType(row.getSourceType());
            export.setSourceId(row.getSourceId());
            export.setReversalOfId(row.getReversalOfId() == null ? "" : String.valueOf(row.getReversalOfId()));
            return export;
        }).toList();
        write(response, "point-records", PointRecordExportRow.class, "积分流水", exportRows);
    }

    // 员工导出（keyword/departmentId/status 筛选，同员工列表口径）
    @Override
    public void exportEmployees(AdminIdentity admin, String keyword, Long departmentId, String status,
                                HttpServletResponse response) {
        EmployeePageQuery query = new EmployeePageQuery();
        query.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
        query.setDepartmentId(departmentId);
        query.setStatus(status);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        List<EmployeeExportRow> rows = employeeMapper.selectExportRows(query).stream()
                .map(vo -> {
                    EmployeeExportRow row = new EmployeeExportRow();
                    row.setName(vo.getName());
                    row.setDepartmentName(vo.getDepartmentName());
                    row.setPointsBalance(vo.getPointsBalance());
                    row.setCumulativePoints(vo.getCumulativePoints());
                    row.setStatus("active".equals(vo.getStatus()) ? "在职" : "离职");
                    return row;
                }).toList();
        write(response, "employees", EmployeeExportRow.class, "员工", rows);
    }

    // 全员积分汇总导出（文档契约：无参数；列 姓名/可用积分/累计积分，累计积分倒序）
    @Override
    public void exportPointsSummary(AdminIdentity admin, HttpServletResponse response) {
        EmployeePageQuery query = new EmployeePageQuery();
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        List<PointsSummaryExportRow> rows = employeeMapper.selectPointsSummaryRows(query).stream()
                .map(vo -> {
                    PointsSummaryExportRow row = new PointsSummaryExportRow();
                    row.setName(vo.getName());
                    row.setPointsBalance(vo.getPointsBalance());
                    row.setCumulativePoints(vo.getCumulativePoints());
                    return row;
                }).toList();
        write(response, "points-summary", PointsSummaryExportRow.class, "全员积分", rows);
    }

    // 兑换记录导出（定稿口径：姓名/兑换商品/兑换时间；status/employeeId/时间开区间筛选，同订单列表口径）
    @Override
    public void exportOrders(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                             Instant createdBefore, HttpServletResponse response) {
        OrderAdminQuery query = new OrderAdminQuery();
        query.setStatus(status);
        query.setEmployeeId(employeeId);
        query.setCreatedAfter(createdAfter);
        query.setCreatedBefore(createdBefore);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        List<OrderExportRow> rows = orderMapper.selectExportRows(query).stream()
                .map(vo -> {
                    OrderExportRow row = new OrderExportRow();
                    row.setEmployeeName(vo.getEmployeeName());
                    row.setGiftName(vo.getGiftName());
                    row.setCreatedAt(TimeUtil.formatDateTime(vo.getCreatedAt()));
                    return row;
                }).toList();
        write(response, "orders", OrderExportRow.class, "兑换记录", rows);
    }

    // 任务审核记录导出（定稿口径：任务领取人/状态/任务名称/任务成果；status/employeeId/时间开区间筛选）
    @Override
    public void exportTaskClaims(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                                 Instant createdBefore, HttpServletResponse response) {
        TaskClaimAdminQuery query = new TaskClaimAdminQuery();
        query.setStatus(status);
        query.setEmployeeId(employeeId);
        query.setCreatedAfter(createdAfter);
        query.setCreatedBefore(createdBefore);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        List<TaskClaimExportRow> rows = taskClaimMapper.selectExportRows(query).stream()
                .map(vo -> {
                    TaskClaimExportRow row = new TaskClaimExportRow();
                    row.setEmployeeName(vo.getEmployeeName());
                    ClaimStatus claimStatus = ClaimStatus.APPROVED.getCode().equals(vo.getStatus()) ? ClaimStatus.APPROVED
                            : ClaimStatus.REJECTED.getCode().equals(vo.getStatus()) ? ClaimStatus.REJECTED
                            : ClaimStatus.PENDING_REVIEW.getCode().equals(vo.getStatus()) ? ClaimStatus.PENDING_REVIEW
                            : ClaimStatus.IN_PROGRESS;
                    row.setStatus(claimStatus.getText());
                    row.setTaskName(vo.getTaskName());
                    row.setSubmittedText(vo.getSubmittedText());
                    return row;
                }).toList();
        write(response, "task-records", TaskClaimExportRow.class, "任务审核记录", rows);
    }

    // 组装积分报表查询条件（month → 当月区间）
    private AdminReportQuery buildPointQuery(AdminIdentity admin, String month, Long employeeId) {
        AdminReportQuery query = new AdminReportQuery();
        query.setEmployeeId(employeeId);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        if (month != null && !month.isBlank()) {
            try {
                query.setMonthStart(TimeUtil.monthStart(month));
                query.setMonthEnd(TimeUtil.monthEnd(month));
            } catch (Exception e) {
                throw BusinessException.badRequest("参数格式不合法");
            }
        }
        return query;
    }

    // 批量装载部门名
    private Map<Long, String> loadDeptNames(List<Long> deptIds) {
        Map<Long, String> names = new HashMap<>();
        List<Long> ids = deptIds.stream().filter(id -> id != null).distinct().toList();
        if (!ids.isEmpty()) {
            for (DepartmentEntity department : departmentMapper.selectByIds(ids)) {
                names.put(department.getId(), department.getName());
            }
        }
        return names;
    }

    // 统一 xlsx 写出（{prefix}-YYYY-MM-DD.xlsx，业务时区日期）
    private <T> void write(HttpServletResponse response, String prefix, Class<T> rowClass, String sheetName,
                           List<T> rows) {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String fileName = prefix + "-" + LocalDate.now(TimeUtil.BUSINESS_ZONE) + ".xlsx";
        response.setHeader("Content-Disposition",
                "attachment; filename=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
        try {
            EasyExcel.write(response.getOutputStream(), rowClass).sheet(sheetName).doWrite(rows);
        } catch (IOException e) {
            throw BusinessException.internal("服务器错误");
        }
    }
}
