package com.yidian.easypoints.rule.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointRuleMapper;
import com.yidian.easypoints.rule.enums.RuleStatus;
import com.yidian.easypoints.rule.pojo.dto.RuleSaveDto;
import com.yidian.easypoints.rule.pojo.entity.PointRuleEntity;
import com.yidian.easypoints.rule.pojo.vo.RuleVo;
import com.yidian.easypoints.rule.service.PointRuleService;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

// 规则中心实现：version 随标题/内容变更递增；publish 仅置 published 不递增版本
@Service
@RequiredArgsConstructor
public class PointRuleServiceImpl implements PointRuleService {

    private final PointRuleMapper pointRuleMapper;

    private final OperationLogMapper operationLogMapper;

    // 全部规则
    @Override
    public List<PointRuleEntity> adminList() {
        return pointRuleMapper.selectAll();
    }

    // 新建规则
    @Override
    @Transactional
    public PointRuleEntity create(RuleSaveDto dto, AdminIdentity admin) {
        validate(dto);
        PointRuleEntity rule = new PointRuleEntity();
        rule.setTitle(dto.getTitle().trim());
        rule.setContent(dto.getContent());
        rule.setVersion(1);
        rule.setStatus(dto.getStatus() == null ? RuleStatus.DRAFT.getCode() : dto.getStatus());
        rule.setUpdatedBy(admin.id());
        pointRuleMapper.insert(rule);
        log(admin, Map.of("ruleId", rule.getId(), "title", rule.getTitle(), "version", rule.getVersion()));
        return rule;
    }

    // 编辑规则（内容变更即版本递增）
    @Override
    @Transactional
    public PointRuleEntity update(long id, RuleSaveDto dto, AdminIdentity admin) {
        PointRuleEntity rule = requireRule(id);
        validate(dto);
        boolean contentChanged = !dto.getTitle().trim().equals(rule.getTitle())
                || !dto.getContent().equals(rule.getContent());
        rule.setTitle(dto.getTitle().trim());
        rule.setContent(dto.getContent());
        if (contentChanged) {
            // 内容/标题变更即递增；仅改状态不递增
            rule.setVersion(rule.getVersion() + 1);
        }
        rule.setUpdatedBy(admin.id());
        pointRuleMapper.update(rule);
        log(admin, Map.of("ruleId", id, "title", rule.getTitle(), "version", rule.getVersion()));
        return pointRuleMapper.selectById(id);
    }

    // 发布规则
    @Override
    @Transactional
    public PointRuleEntity publish(long id, AdminIdentity admin) {
        requireRule(id);
        pointRuleMapper.updateStatus(id, RuleStatus.PUBLISHED.getCode());
        log(admin, Map.of("ruleId", id, "status", RuleStatus.PUBLISHED.getCode()));
        return pointRuleMapper.selectById(id);
    }

    // 员工端已发布规则（精简行）
    @Override
    public List<RuleVo> miniappList() {
        return pointRuleMapper.selectPublished().stream().map(rule -> {
            RuleVo vo = new RuleVo();
            vo.setId(rule.getId());
            vo.setTitle(rule.getTitle());
            vo.setContent(rule.getContent());
            vo.setVersion(rule.getVersion());
            vo.setUpdatedAt(rule.getUpdatedAt());
            return vo;
        }).toList();
    }

    // 参数校验（标题/内容必填，状态合法）
    private void validate(RuleSaveDto dto) {
        if (dto == null || dto.getTitle() == null || dto.getTitle().isBlank()
                || dto.getContent() == null || dto.getContent().isBlank()
                || (dto.getStatus() != null && RuleStatus.fromCode(dto.getStatus()) == null)) {
            throw BusinessException.badRequest("参数格式不合法");
        }
    }

    // 规则存在性校验
    private PointRuleEntity requireRule(long id) {
        PointRuleEntity rule = pointRuleMapper.selectById(id);
        if (rule == null) {
            throw BusinessException.notFound("规则不存在");
        }
        return rule;
    }

    // 写操作日志（规则域统一 action=rules.updated）
    private void log(AdminIdentity admin, Object payload) {
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("rules.updated");
        log.setPayload(JsonUtil.toJson(payload));
        operationLogMapper.insert(log);
    }
}
