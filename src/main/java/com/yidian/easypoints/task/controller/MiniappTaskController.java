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

// 员工端任务大厅：可领取任务/领取/我的任务/提交成果
@RestController
@RequestMapping("/miniapp")
@RequiredArgsConstructor
public class MiniappTaskController {

    private final TaskService taskService;

    // 任务大厅（active 且在有效期内；含 claimedByMe）
    @GetMapping("/tasks")
    public BaseResult<PageResult<TaskVo>> tasks(@CurrentEmployee EmployeeIdentity employee,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(taskService.miniappList(employee.id(), page, pageSize));
    }

    // 领取任务
    @PostMapping("/tasks/{id}/claim")
    public ResponseEntity<BaseResult<TaskClaimEntity>> claim(@CurrentEmployee EmployeeIdentity employee,
                                                             @PathVariable long id) {
        return ResponseEntity.status(201).body(BaseResult.success(taskService.claim(employee.id(), id)));
    }

    // 我的任务（含已下架/删除任务历史，行内带任务快照）
    @GetMapping("/task-claims")
    public BaseResult<PageResult<TaskClaimVo>> myClaims(@CurrentEmployee EmployeeIdentity employee,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) Integer page,
                                                        @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(taskService.myClaims(employee.id(), status, page, pageSize));
    }

    // 提交成果（文字 + 佐证图片 ≤9 张）
    @PostMapping("/task-claims/{id}/submit")
    public BaseResult<TaskClaimEntity> submit(@CurrentEmployee EmployeeIdentity employee, @PathVariable long id,
                                              @RequestBody(required = false) TaskSubmitDto dto) {
        return BaseResult.success(taskService.submit(employee.id(), id, dto));
    }
}
