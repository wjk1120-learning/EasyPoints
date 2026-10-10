package com.yidian.easypoints.rule.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.annotation.RequireContentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.rule.pojo.vo.RuleContentVo;
import com.yidian.easypoints.rule.service.PointRuleService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 管理端规则单对象契约（/admin/rules，管理端文档契约；富文本原样存取，保存即生效）
@RestController
@RequestMapping("/admin/rules")
@RequiredArgsConstructor
public class AdminRuleContentController {

    private final PointRuleService pointRuleService;

    // 获取当前生效规则（{content, updatedAt, updatedBy}；无规则时 content 为空串）
    @GetMapping
    @RequireContentAdmin
    public BaseResult<RuleContentVo> current() {
        return BaseResult.success(pointRuleService.currentContent());
    }

    // 保存规则内容（upsert 当前生效单行；100KB 上限；保存后即时生效）
    @PutMapping
    @RequireContentAdmin
    public BaseResult<RuleContentVo> save(@RequestBody RuleContentSaveDto dto,
                                          @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(pointRuleService.saveContent(admin, dto == null ? null : dto.getContent()));
    }

    // 保存入参（文档契约：{content}）
    @Data
    public static class RuleContentSaveDto {

        // 规则富文本 HTML
        private String content;
    }
}
