package com.yidian.easypoints.rule.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.annotation.RequireContentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.rule.pojo.dto.RuleSaveDto;
import com.yidian.easypoints.rule.pojo.entity.PointRuleEntity;
import com.yidian.easypoints.rule.service.PointRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 管理端规则中心（内容管理类接口，department_admin 403）
@RestController
@RequestMapping("/admin/point-rules")
@RequiredArgsConstructor
public class AdminRuleController {

    private final PointRuleService pointRuleService;

    // 全部规则（含 draft）
    @GetMapping
    @RequireContentAdmin
    public BaseResult<List<PointRuleEntity>> list() {
        return BaseResult.success(pointRuleService.adminList());
    }

    // 新建规则
    @PostMapping
    @RequireContentAdmin
    public ResponseEntity<BaseResult<PointRuleEntity>> create(@RequestBody RuleSaveDto dto,
                                                              @CurrentAdmin AdminIdentity admin) {
        return ResponseEntity.status(201).body(BaseResult.success(pointRuleService.create(dto, admin)));
    }

    // 编辑规则（版本随内容递增）
    @PutMapping("/{id}")
    @RequireContentAdmin
    public BaseResult<PointRuleEntity> update(@PathVariable long id, @RequestBody RuleSaveDto dto,
                                              @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(pointRuleService.update(id, dto, admin));
    }

    // 发布规则
    @PostMapping("/{id}/publish")
    @RequireContentAdmin
    public BaseResult<PointRuleEntity> publish(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(pointRuleService.publish(id, admin));
    }
}
