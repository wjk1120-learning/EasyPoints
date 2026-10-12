package com.yidian.easypoints.point.service.impl;

import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.DepartmentEntity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.pojo.vo.EmployeeVo;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.mapper.DepartmentMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.point.pojo.dto.HallQuery;
import com.yidian.easypoints.point.pojo.dto.PointRecordQuery;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.pojo.vo.HallItemVo;
import com.yidian.easypoints.point.pojo.vo.HomeVo;
import com.yidian.easypoints.point.pojo.vo.LeaderboardEntryVo;
import com.yidian.easypoints.point.pojo.vo.LeaderboardRowVo;
import com.yidian.easypoints.point.pojo.vo.PointRecordItemVo;
import com.yidian.easypoints.point.service.PointQueryService;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 员工端积分查询实现：月份归组与月份区间按业务时区（TimeUtil.BUSINESS_ZONE，东八区）口径
@Service
@RequiredArgsConstructor
public class PointQueryServiceImpl implements PointQueryService {

    private final PointRecordMapper pointRecordMapper;

    private final EmployeeMapper employeeMapper;

    private final DepartmentMapper departmentMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    // 本人明细：月内倒序 + 按月分组（LinkedHashMap 保持插入=月份降序）
    @Override
    public Map<String, List<PointRecordItemVo>> myRecords(long employeeId, String month, String category,
                                                          String pointsDirection) {
        PointRecordQuery query = new PointRecordQuery();
        query.setEmployeeId(employeeId);
        // month 可选（不传=全部月份分组返回）
        if (month != null && !month.isBlank()) {
            try {
                query.setMonthStart(TimeUtil.monthStart(month));
                query.setMonthEnd(TimeUtil.monthEnd(month));
            } catch (Exception e) {
                throw BusinessException.badRequest("参数格式不合法");
            }
        }
        applyCategory(query, category, pointsDirection);
        Map<String, List<PointRecordItemVo>> grouped = new LinkedHashMap<>();
        for (PointRecordEntity record : pointRecordMapper.selectByEmployee(query)) {
            String key = monthKey(record.getOccurredAt());
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(toItem(record, key));
        }
        return grouped;
    }

    // 首页聚合
    @Override
    public HomeVo home(long employeeId) {
        EmployeeEntity employee = employeeMapper.selectById(employeeId);
        if (employee == null) {
            throw BusinessException.notFound("员工不存在");
        }
        LocalDate firstDay = LocalDate.now(TimeUtil.BUSINESS_ZONE).withDayOfMonth(1);
        Integer monthDelta = pointRecordMapper.selectMonthDelta(employeeId,
                firstDay.atStartOfDay(TimeUtil.BUSINESS_ZONE).toInstant(),
                firstDay.plusMonths(1).atStartOfDay(TimeUtil.BUSINESS_ZONE).toInstant());
        return new HomeVo(toEmployeeVo(employee), employee.getPointsBalance(), employee.getCumulativePoints(),
                employee.getCumulativePoints(), monthDelta == null ? 0 : monthDelta,
                messageOutboxMapper.countUnread(employeeId),
                pointRecordMapper.selectRecentByEmployee(employeeId, 3));
    }

    // 积分大厅分页
    @Override
    public PageResult<HallItemVo> hall(Integer page, Integer pageSize, String month, String pointsDirection,
                                       String keyword) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        HallQuery query = new HallQuery();
        if (month != null && !month.isBlank()) {
            try {
                query.setMonthStart(TimeUtil.monthStart(month));
                query.setMonthEnd(TimeUtil.monthEnd(month));
            } catch (Exception e) {
                throw BusinessException.badRequest("参数格式不合法");
            }
        }
        query.setDirection(direction(pointsDirection));
        query.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        return PageResult.of(pointRecordMapper.countHall(query), pointRecordMapper.selectHallPage(query));
    }

    // 大厅增量（角标红点：since 游标宽容解析，兼容 ISO-Z 与 yyyy-MM-dd HH:mm:ss）
    @Override
    public Map<String, Object> hallUnreadCount(String since) {
        Instant sinceInstant = null;
        if (since != null && !since.isBlank()) {
            try {
                sinceInstant = TimeUtil.parseInstant(since);
            } catch (Exception e) {
                throw BusinessException.badRequest("参数格式不合法");
            }
        }
        // 无游标时 count=0（首次进入大厅）；空库时 max() 为 NULL，Map.of 拒绝 null 值需用可空容器
        long count = sinceInstant == null ? 0 : pointRecordMapper.countHallSince(sinceInstant);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("count", count);
        result.put("latestOccurredAt", pointRecordMapper.selectHallLatestOccurredAt());
        return result;
    }

    // 双榜排名（rank 按查询顺序填充）
    @Override
    public List<LeaderboardEntryVo> leaderboard(String dimension) {
        boolean realtime = !"cumulative".equals(dimension);
        List<LeaderboardRowVo> rows = realtime
                ? employeeMapper.selectLeaderboardByBalance()
                : employeeMapper.selectLeaderboardByCumulative();
        List<LeaderboardEntryVo> entries = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            LeaderboardRowVo row = rows.get(i);
            LeaderboardEntryVo entry = new LeaderboardEntryVo();
            entry.setRank(i + 1);
            entry.setId(row.getId());
            entry.setName(row.getName());
            entry.setDepartmentName(row.getDepartmentName());
            entry.setPoints(row.getPoints());
            entry.setAvailablePoints(row.getPointsBalance());
            entry.setActualPoints(row.getCumulativePoints());
            entry.setDimension(realtime ? "realtime" : "cumulative");
            entries.add(entry);
        }
        return entries;
    }

    // category/pointsDirection → 明细筛选（兼容旧参 positive/negative 等价 increase/decrease）
    private void applyCategory(PointRecordQuery query, String category, String pointsDirection) {
        if ("manual".equals(category)) {
            query.setManualOnly(true);
        } else if ("increase".equals(category) || "positive".equals(category)
                || "positive".equals(pointsDirection) || "increase".equals(pointsDirection)) {
            query.setDirection(1);
        } else if ("decrease".equals(category) || "negative".equals(category)
                || "negative".equals(pointsDirection) || "decrease".equals(pointsDirection)) {
            query.setDirection(-1);
        }
    }

    // 方向参数 → 1/-1/null
    private Integer direction(String pointsDirection) {
        if ("positive".equals(pointsDirection) || "increase".equals(pointsDirection)) {
            return 1;
        }
        if ("negative".equals(pointsDirection) || "decrease".equals(pointsDirection)) {
            return -1;
        }
        return null;
    }

    // 月份归组键（业务时区）
    private String monthKey(Instant occurredAt) {
        return TimeUtil.monthKey(occurredAt);
    }

    // 流水 → 明细行（附归组键）
    private PointRecordItemVo toItem(PointRecordEntity record, String monthKey) {
        PointRecordItemVo item = new PointRecordItemVo();
        item.setId(record.getId());
        item.setEmployeeId(record.getEmployeeId());
        item.setPointsDelta(record.getPointsDelta());
        item.setCumulativePointsDelta(record.getCumulativePointsDelta());
        item.setType(record.getType());
        item.setSourceType(record.getSourceType());
        item.setSourceId(record.getSourceId());
        item.setOperatorId(record.getOperatorId());
        item.setOperatorName(record.getOperatorName());
        item.setRemark(record.getRemark());
        item.setReversalOfId(record.getReversalOfId());
        item.setOccurredAt(record.getOccurredAt());
        item.setCreatedAt(record.getCreatedAt());
        item.setMonth(monthKey);
        return item;
    }

    // 员工实体 → 展示对象（补部门名）
    private EmployeeVo toEmployeeVo(EmployeeEntity employee) {
        EmployeeVo vo = new EmployeeVo();
        vo.setId(employee.getId());
        vo.setWecomUserId(employee.getWecomUserId());
        vo.setName(employee.getName());
        vo.setDepartmentId(employee.getDepartmentId());
        DepartmentEntity department = departmentMapper.selectById(employee.getDepartmentId());
        vo.setDepartmentName(department == null ? null : department.getName());
        vo.setPointsBalance(employee.getPointsBalance());
        vo.setAvailablePoints(employee.getPointsBalance());
        vo.setCumulativePoints(employee.getCumulativePoints());
        vo.setStatus(employee.getStatus());
        vo.setCreatedAt(employee.getCreatedAt());
        return vo;
    }
}
