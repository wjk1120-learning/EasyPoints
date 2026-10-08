package com.yidian.easypoints.appeal.controller;

import com.yidian.easypoints.appeal.pojo.dto.AppealCreateDto;
import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.appeal.service.AppealService;
import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 员工端申诉：提交（四类目标）+ 我的申诉
@RestController
@RequestMapping("/miniapp/appeals")
@RequiredArgsConstructor
public class MiniappAppealController {

    private final AppealService appealService;

    // 提交申诉（point_changed 消息 payload.pointRecordId 可直接作 targetId）
    @PostMapping
    public ResponseEntity<BaseResult<AppealEntity>> create(@CurrentEmployee EmployeeIdentity employee,
                                                           @RequestBody AppealCreateDto dto) {
        return ResponseEntity.status(201).body(BaseResult.success(appealService.create(employee.id(), dto)));
    }

    // 我的申诉分页（含两阶段处理进度与结果）
    @GetMapping
    public BaseResult<PageResult<AppealEntity>> myList(@CurrentEmployee EmployeeIdentity employee,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(appealService.myList(employee.id(), status, page, pageSize));
    }
}
