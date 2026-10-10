package com.yidian.easypoints.system.service.impl;

import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.mapper.AdminMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.system.pojo.vo.OpLogVo;
import com.yidian.easypoints.system.service.OperationLogQueryService;
import com.yidian.easypoints.system.util.OperationLogEnricher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 操作日志查询实现：富化所需的员工/管理员姓名批量装载，不在行内逐条回查
@Service
@RequiredArgsConstructor
public class OperationLogQueryServiceImpl implements OperationLogQueryService {

    // traceId 的日期段格式（业务时区）
    private static final DateTimeFormatter TRACE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
            .withZone(TimeUtil.BUSINESS_ZONE);

    private final OperationLogMapper operationLogMapper;

    private final EmployeeMapper employeeMapper;

    private final AdminMapper adminMapper;

    // 日志分页 + 富化
    @Override
    public PageResult<OpLogVo> page(String action, String actorId, String type, Instant createdAfter,
                                    Instant createdBefore, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        List<OperationLogEntity> rows = operationLogMapper.selectPage(action, actorId, type, createdAfter,
                createdBefore, window.offset(), window.pageSize());
        Map<Long, String> employeeNames = loadEmployeeNames(rows);
        Map<Long, String> adminNames = loadAdminNames(rows);
        List<OpLogVo> enriched = rows.stream().map(row -> enrich(row, employeeNames, adminNames)).toList();
        return PageResult.of(operationLogMapper.countPage(action, actorId, type, createdAfter, createdBefore),
                enriched);
    }

    // 单行富化
    private OpLogVo enrich(OperationLogEntity row, Map<Long, String> employeeNames, Map<Long, String> adminNames) {
        OpLogVo vo = new OpLogVo();
        vo.setId(row.getId());
        vo.setActorId(row.getActorId());
        vo.setAction(row.getAction());
        Map<String, Object> payload;
        try {
            payload = JsonUtil.readMap(row.getPayload());
        } catch (Exception e) {
            // 历史脏数据兜底：原样透传不可解析的 payload
            payload = Map.of("raw", row.getPayload());
        }
        vo.setPayload(payload);
        vo.setCreatedAt(row.getCreatedAt());
        vo.setActionText(OperationLogEnricher.actionText(row.getAction(), payload));
        vo.setActorText(actorText(row, employeeNames, adminNames));
        vo.setBusinessSummary(OperationLogEnricher.businessSummary(row.getAction(), payload));
        vo.setTargetLabel(OperationLogEnricher.targetLabel(row.getAction(), payload));
        vo.setRemark(OperationLogEnricher.remarkOf(payload));
        vo.setTraceId("trace-" + TRACE_DATE.format(row.getCreatedAt()) + "-"
                + sanitize(OperationLogEnricher.traceBusinessKey(row.getAction(), payload, row.getId())));
        vo.setResultText("成功");
        return vo;
    }

    // 操作者中文：system → 系统；员工动作按员工、其余按管理员（查无此人回退另一身份）
    private String actorText(OperationLogEntity row, Map<Long, String> employeeNames, Map<Long, String> adminNames) {
        String actorId = row.getActorId();
        if (actorId == null || actorId.isBlank() || "system".equals(actorId)) {
            return "系统";
        }
        long id;
        try {
            id = Long.parseLong(actorId);
        } catch (NumberFormatException e) {
            return "系统";
        }
        if (OperationLogEnricher.isEmployeeAction(row.getAction())) {
            String name = employeeNames.getOrDefault(id, adminNames.get(id));
            return name != null ? name + " (" + id + ")" : "未知 (" + id + ")";
        }
        String name = adminNames.getOrDefault(id, employeeNames.get(id));
        return name != null ? name + " (" + id + ")" : "未知 (" + id + ")";
    }

    // 批量装载员工姓名
    private Map<Long, String> loadEmployeeNames(List<OperationLogEntity> rows) {
        List<Long> ids = rows.stream().map(OperationLogEntity::getActorId)
                .filter(id -> id != null && id.chars().allMatch(Character::isDigit) && !id.isBlank())
                .map(Long::parseLong).distinct().toList();
        Map<Long, String> names = new HashMap<>();
        if (!ids.isEmpty()) {
            for (EmployeeEntity employee : employeeMapper.selectByIds(ids)) {
                names.put(employee.getId(), employee.getName());
            }
        }
        return names;
    }

    // 批量装载管理员姓名
    private Map<Long, String> loadAdminNames(List<OperationLogEntity> rows) {
        List<Long> ids = rows.stream().map(OperationLogEntity::getActorId)
                .filter(id -> id != null && id.chars().allMatch(Character::isDigit) && !id.isBlank())
                .map(Long::parseLong).distinct().toList();
        Map<Long, String> names = new HashMap<>();
        if (!ids.isEmpty()) {
            for (AdminEntity admin : adminMapper.selectByIds(ids)) {
                names.put(admin.getId(), admin.getName());
            }
        }
        return names;
    }

    // trace 业务键清洗（仅保留 [a-zA-Z0-9_-]）
    private String sanitize(String key) {
        return key == null ? "" : key.replaceAll("[^a-zA-Z0-9_-]", "");
    }
}
