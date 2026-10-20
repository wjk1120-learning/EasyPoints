package com.yidian.easypoints.rule.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.AdminMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointRuleMapper;
import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.rule.enums.RuleStatus;
import com.yidian.easypoints.rule.pojo.dto.RuleSaveDto;
import com.yidian.easypoints.rule.pojo.entity.PointRuleEntity;
import com.yidian.easypoints.rule.pojo.vo.RuleContentVo;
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

    // 单对象契约内容长度上限（100KB）
    private static final int MAX_CONTENT_CHARS = 100 * 1024;

    // 无任何已发布规则时的默认标题
    private static final String DEFAULT_TITLE = "积分规则";

    private final PointRuleMapper pointRuleMapper;

    private final AdminMapper adminMapper;

    private final OperationLogMapper operationLogMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    private final EmployeeMapper employeeMapper;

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
        // 已发布规则内容变化（含编辑时直接置为发布）才通知：草稿编辑对员工不可见
        String effectiveStatus = dto.getStatus() == null ? rule.getStatus() : dto.getStatus();
        if (contentChanged && RuleStatus.PUBLISHED.getCode().equals(effectiveStatus)) {
            notifyRuleChange(rule, "updated");
        }
        return pointRuleMapper.selectById(id);
    }

    // 发布规则
    @Override
    @Transactional
    public PointRuleEntity publish(long id, AdminIdentity admin) {
        requireRule(id);
        pointRuleMapper.updateStatus(id, RuleStatus.PUBLISHED.getCode());
        log(admin, Map.of("ruleId", id, "status", RuleStatus.PUBLISHED.getCode()));
        PointRuleEntity rule = pointRuleMapper.selectById(id);
        notifyRuleChange(rule, "published");
        return rule;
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

    // 当前生效规则内容（文档契约单对象；无已发布规则时 content 为空串）
    @Override
    public RuleContentVo currentContent() {
        List<PointRuleEntity> published = pointRuleMapper.selectPublished();
        return toContentVo(published.isEmpty() ? null : published.get(0));
    }

    // 保存当前生效规则内容（upsert 最新 published 单行：已有则原行更新，否则新建；内容变更 version+1）
    @Override
    @Transactional
    public RuleContentVo saveContent(AdminIdentity admin, String content) {
        if (content == null || content.isBlank()) {
            throw BusinessException.badRequest("规则内容不能为空");
        }
        if (content.length() > MAX_CONTENT_CHARS) {
            throw BusinessException.badRequest("规则内容超出长度上限（100KB）");
        }
        List<PointRuleEntity> published = pointRuleMapper.selectPublished();
        PointRuleEntity rule = published.isEmpty() ? null : published.get(0);
        if (rule == null) {
            rule = new PointRuleEntity();
            rule.setTitle(DEFAULT_TITLE);
            rule.setContent(content);
            rule.setVersion(1);
            rule.setStatus(RuleStatus.PUBLISHED.getCode());
            rule.setUpdatedBy(admin.id());
            pointRuleMapper.insert(rule);
            notifyRuleChange(rule, "published");
        } else {
            boolean contentChanged = !content.equals(rule.getContent());
            if (contentChanged) {
                rule.setVersion(rule.getVersion() + 1);
            }
            rule.setContent(content);
            rule.setUpdatedBy(admin.id());
            pointRuleMapper.update(rule);
            if (contentChanged) {
                notifyRuleChange(rule, "updated");
            }
        }
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("rule.updated");
        log.setPayload(JsonUtil.toJson(Map.of("ruleId", rule.getId(), "version", rule.getVersion())));
        operationLogMapper.insert(log);
        return toContentVo(pointRuleMapper.selectById(rule.getId()));
    }

    // 规则实体 → 单对象契约 VO（updatedBy 解析为管理员姓名）
    private RuleContentVo toContentVo(PointRuleEntity rule) {
        RuleContentVo vo = new RuleContentVo();
        if (rule == null) {
            vo.setContent("");
            return vo;
        }
        vo.setContent(rule.getContent());
        vo.setUpdatedAt(rule.getUpdatedAt());
        vo.setUpdatedBy(resolveAdminName(rule.getUpdatedBy()));
        return vo;
    }

    // 管理员 ID → 姓名（管理员已删除时回退 ID 文本）
    private String resolveAdminName(Long adminId) {
        if (adminId == null) {
            return null;
        }
        AdminEntity admin = adminMapper.selectById(adminId);
        return admin == null || admin.getName() == null ? String.valueOf(adminId) : admin.getName();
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

    // 规则对员工可见的变化 → 全体在职员工入队 rule_update（复用 outbox 派发链路：通知中心 + 企微应用消息）
    private void notifyRuleChange(PointRuleEntity rule, String action) {
        for (Long employeeId : employeeMapper.selectActiveIds()) {
            MessageOutboxEntity outbox = new MessageOutboxEntity();
            outbox.setEmployeeId(employeeId);
            outbox.setType("rule_update");
            outbox.setPayload(JsonUtil.toJson(Map.of(
                    "ruleId", rule.getId(),
                    "title", rule.getTitle(),
                    "version", rule.getVersion(),
                    "action", action)));
            outbox.setStatus("pending");
            outbox.setRetryCount(0);
            messageOutboxMapper.insert(outbox);
        }
    }
}
