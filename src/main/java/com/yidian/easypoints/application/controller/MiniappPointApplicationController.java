package com.yidian.easypoints.application.controller;

import com.yidian.easypoints.application.pojo.dto.ApplicationCreateDto;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.application.service.PointApplicationService;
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

// 员工端积分申请：提交 + 我的申请
@RestController
@RequestMapping("/miniapp/point-applications")
@RequiredArgsConstructor
public class MiniappPointApplicationController {

    private final PointApplicationService pointApplicationService;

    // 提交申请（幂等锁防双击）
    @PostMapping
    public ResponseEntity<BaseResult<PointApplicationEntity>> create(@CurrentEmployee EmployeeIdentity employee,
                                                                     @RequestBody ApplicationCreateDto dto) {
        return ResponseEntity.status(201).body(BaseResult.success(
                pointApplicationService.create(employee.id(), dto)));
    }

    // 我的申请分页（创建倒序）
    @GetMapping
    public BaseResult<PageResult<PointApplicationEntity>> myList(@CurrentEmployee EmployeeIdentity employee,
                                                                 @RequestParam(required = false) String status,
                                                                 @RequestParam(required = false) Integer page,
                                                                 @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(pointApplicationService.myList(employee.id(), status, page, pageSize));
    }
}
