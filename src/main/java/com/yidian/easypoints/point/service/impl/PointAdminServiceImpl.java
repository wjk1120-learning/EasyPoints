package com.yidian.easypoints.point.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.pojo.dto.MonthlyBatchDto;
import com.yidian.easypoints.point.pojo.dto.PointAdjustmentDto;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.service.PointAdminService;
import com.yidian.easypoints.point.service.PointsLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

// 管理端积分操作实现：人工校验文案按附录 A 精确匹配；入账统一走台账
@Service
@RequiredArgsConstructor
public class PointAdminServiceImpl implements PointAdminService {

    // 月份格式（YYYY-MM）
    private static final Pattern MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private final PointsLedgerService pointsLedgerService;

    private final RbacService rbacService;

    private final EmployeeMapper employeeMapper;

    private final PointRecordMapper pointRecordMapper;

    // 单笔奖惩：备注与非零校验（附录文案）→ 辖属校验 → 台账入账
    @Override
    @Transactional
    public PointRecordEntity adjust(AdminIdentity admin, PointAdjustmentDto dto) {
        if (dto == null || dto.getPointsDelta() == null || dto.getPointsDelta() == 0) {
            throw BusinessException.badRequest("积分变动值必须为非零数字");
        }
        if (dto.getRemark() == null || dto.getRemark().isBlank()) {
            throw BusinessException.badRequest("单笔奖惩积分必须填写变动原因备注");
        }
        EmployeeEntity employee = employeeMapper.selectById(dto.getEmployeeId());
        if (employee == null) {
            throw BusinessException.notFound("员工不存在");
        }
        rbacService.requireManageEmployee(admin, employee);
        return pointsLedgerService.post(LedgerInput.builder()
                .employeeId(employee.getId())
                .pointsDelta(dto.getPointsDelta())
                .type(dto.getType())
                .sourceType("manual_adjustment")
                .operatorId(admin.id())
                .operatorName(admin.name())
                .remark(dto.getRemark())
                .build());
    }

    // 月度批量录分：批量辖属预校验（一次 IN 查询）→ 逐条入账（单人备注覆盖统一备注）
    @Override
    @Transactional
    public List<PointRecordEntity> monthlyBatch(AdminIdentity admin, MonthlyBatchDto dto) {
        if (dto == null || dto.getMonth() == null || !MONTH_PATTERN.matcher(dto.getMonth()).matches()
                || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        // 备注校验：单人为空可用统一批注，二者皆空 → 400（附录文案）
        for (MonthlyBatchDto.Item item : dto.getItems()) {
            if ((item.getRemark() == null || item.getRemark().isBlank())
                    && (dto.getBatchRemark() == null || dto.getBatchRemark().isBlank())) {
                throw BusinessException.badRequest("月度批量录分必须填写统一备注或单人备注");
            }
            if (item.getPointsDelta() == null || item.getPointsDelta() == 0) {
                throw BusinessException.badRequest("积分变动值必须为非零数字");
            }
        }
        // 事务前一次 IN 查询批量校验辖属与存在性：任一越权整体 403、任一不存在整体 404
        Map<Long, EmployeeEntity> employees = loadEmployees(dto.getItems());
        for (MonthlyBatchDto.Item item : dto.getItems()) {
            EmployeeEntity employee = employees.get(item.getEmployeeId());
            if (employee == null) {
                throw BusinessException.notFound("员工不存在");
            }
            rbacService.requireManageEmployee(admin, employee);
        }
        // 入账前按员工 ID 排序：固定员工行锁的获取顺序，防两笔并发批量互相持锁死锁
        List<MonthlyBatchDto.Item> items = dto.getItems().stream()
                .sorted(java.util.Comparator.comparing(MonthlyBatchDto.Item::getEmployeeId,
                        java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())))
                .toList();
        List<PointRecordEntity> records = new ArrayList<>(items.size());
        for (MonthlyBatchDto.Item item : items) {
            String remark = (item.getRemark() != null && !item.getRemark().isBlank())
                    ? item.getRemark() : dto.getBatchRemark();
            records.add(pointsLedgerService.post(LedgerInput.builder()
                    .employeeId(item.getEmployeeId())
                    .pointsDelta(item.getPointsDelta())
                    .sourceType("monthly_performance")
                    .sourceId(dto.getMonth())
                    .operatorId(admin.id())
                    .operatorName(admin.name())
                    .remark(remark)
                    .build()));
        }
        return records;
    }

    // 冲正：原流水存在性与冲正边界校验 → 台账入账（双维度显式取反）
    @Override
    @Transactional
    public PointRecordEntity reverse(AdminIdentity admin, long recordId, String remark) {
        if (remark == null || remark.isBlank()) {
            throw BusinessException.badRequest("冲正必须填写原因备注");
        }
        PointRecordEntity original = pointRecordMapper.selectById(recordId);
        if (original == null) {
            throw BusinessException.notFound("原积分流水不存在");
        }
        // 冲正边界：冲正流水不可再冲正；同流水不可重复冲正（reversal_of_id 唯一指向）
        if ("reversal".equals(original.getSourceType())) {
            throw BusinessException.badRequest("冲正流水不能再次冲正");
        }
        if (pointRecordMapper.countReversalOf(original.getId()) > 0) {
            throw BusinessException.badRequest("该积分流水已被冲正，不能重复冲正");
        }
        EmployeeEntity employee = employeeMapper.selectById(original.getEmployeeId());
        if (employee == null) {
            throw BusinessException.notFound("员工不存在");
        }
        rbacService.requireManageEmployee(admin, employee);
        try {
            return pointsLedgerService.post(LedgerInput.builder()
                    .employeeId(original.getEmployeeId())
                    .pointsDelta(-original.getPointsDelta())
                    .cumulativePointsDelta(-original.getCumulativePointsDelta())
                    .sourceType("reversal")
                    .sourceId(String.valueOf(original.getId()))
                    .operatorId(admin.id())
                    .operatorName(admin.name())
                    .remark(remark)
                    .reversalOfId(original.getId())
                    .build());
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // uk_pr_reversal 并发兜底：前置 count 检查与入账之间的竞态由唯一键终结，后提交者转 400
            throw BusinessException.badRequest("该积分流水已被冲正，不能重复冲正");
        }
    }

    // 一次 IN 查询装载全部目标员工（批量辖属预校验）
    private Map<Long, EmployeeEntity> loadEmployees(List<MonthlyBatchDto.Item> items) {
        List<Long> ids = items.stream().map(MonthlyBatchDto.Item::getEmployeeId).distinct().toList();
        Map<Long, EmployeeEntity> map = new HashMap<>();
        for (EmployeeEntity employee : employeeMapper.selectByIds(ids)) {
            map.put(employee.getId(), employee);
        }
        return map;
    }
}
