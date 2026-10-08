package com.yidian.easypoints.rule.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.rule.pojo.dto.RuleSaveDto;
import com.yidian.easypoints.rule.pojo.entity.PointRuleEntity;
import com.yidian.easypoints.rule.pojo.vo.RuleVo;

import java.util.List;

// 规则中心：管理端 CRUD/发布（版本随内容递增）+ 员工端已发布列表
public interface PointRuleService {

    // 全部规则（管理端含 draft）
    List<PointRuleEntity> adminList();

    // 新建规则
    PointRuleEntity create(RuleSaveDto dto, AdminIdentity admin);

    // 编辑规则（标题/内容变更即 version+1；publish 不递增）
    PointRuleEntity update(long id, RuleSaveDto dto, AdminIdentity admin);

    // 发布规则
    PointRuleEntity publish(long id, AdminIdentity admin);

    // 员工端已发布规则（仅 published）
    List<RuleVo> miniappList();
}
