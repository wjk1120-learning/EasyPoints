package com.yidian.easypoints.task.controller;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.task.pojo.dto.TaskSubmitDto;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import com.yidian.easypoints.task.pojo.vo.TaskVo;
import com.yidian.easypoints.task.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 员工端任务大厅：可领取任务/领取/我的任务/提交成果（个人视角状态：open/记录状态）
@RestController
@RequestMapping("/miniapp")
@RequiredArgsConstructor
public class MiniappTaskController {

    private final TaskService taskService;

    // 任务大厅（scope=all 可领取任务+个人视角状态 / mine 我领取提交过的；缺省 all；截止临近在前）
    @GetMapping("/tasks")
    public BaseResult<PageResult<TaskVo>> tasks(@CurrentEmployee EmployeeIdentity employee,
                                                @RequestParam(required = false) String scope,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(taskService.miniappList(employee.id(), scope, page, pageSize));
    }

    // 领取任务 → 201，任务行（status=in_progress）
    @PostMapping("/tasks/{id}/claim")
    public ResponseEntity<BaseResult<TaskVo>> claim(@CurrentEmployee EmployeeIdentity employee,
                                                    @PathVariable long id) {
        return ResponseEntity.status(201).body(BaseResult.success(taskService.claim(employee.id(), id)));
    }

    // 按任务 ID 提交成果（小程序契约路由：{content 必填非空, evidenceImages? ≤9}）→ 201，任务行（status=pending_review）
    @PostMapping("/tasks/{id}/submit")
    public ResponseEntity<BaseResult<TaskVo>> submitByTask(@CurrentEmployee EmployeeIdentity employee,
                                                           @PathVariable long id,
                                                           @RequestBody(required = false) TaskSubmitDto dto) {
        return ResponseEntity.status(201).body(BaseResult.success(taskService.submitByTask(employee.id(), id, dto)));
    }

    // 我的任务（含已下架/删除任务历史，行内带任务快照）
    @GetMapping("/task-claims")
    public BaseResult<PageResult<TaskClaimVo>> myClaims(@CurrentEmployee EmployeeIdentity employee,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) Integer page,
                                                        @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(taskService.myClaims(employee.id(), status, page, pageSize));
    }

    // 提交成果（兼容旧路由：按领取记录 ID；text/content 均可）
    @PostMapping("/task-claims/{id}/submit")
    public BaseResult<TaskClaimEntity> submit(@CurrentEmployee EmployeeIdentity employee, @PathVariable long id,
                                              @RequestBody(required = false) TaskSubmitDto dto) {
        return BaseResult.success(taskService.submit(employee.id(), id, dto));
    }
}
