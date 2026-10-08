package com.yidian.easypoints.rule.controller;

import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.rule.pojo.vo.RuleVo;
import com.yidian.easypoints.rule.service.PointRuleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 员工端规则中心（仅 published；发布后下次进入即拉新）
@RestController
@RequiredArgsConstructor
public class MiniappRuleController {

    private final PointRuleService pointRuleService;

    // 已发布规则列表
    @GetMapping("/miniapp/rules")
    public BaseResult<List<RuleVo>> list() {
        return BaseResult.success(pointRuleService.miniappList());
    }
}
