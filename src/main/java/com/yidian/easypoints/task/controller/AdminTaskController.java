package com.yidian.easypoints.task.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.annotation.RequireContentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.task.pojo.dto.TaskSaveDto;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import com.yidian.easypoints.task.pojo.vo.AdminTaskDetailVo;
import com.yidian.easypoints.task.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 管理端任务管理（内容管理类接口，department_admin 403）
@RestController
@RequestMapping("/admin/tasks")
@RequiredArgsConstructor
public class AdminTaskController {

    private final TaskService taskService;

    // 任务分页（含 deleted）
    @GetMapping
    @RequireContentAdmin
    public BaseResult<PageResult<TaskEntity>> page(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(taskService.adminPage(status, page, pageSize));
    }

    // 任务详情（编辑回显：Task 行 + 部门范围 ID/名称）
    @GetMapping("/{id}")
    @RequireContentAdmin
    public BaseResult<AdminTaskDetailVo> detail(@PathVariable long id) {
        return BaseResult.success(taskService.adminDetail(id));
    }

    // 新建任务
    @PostMapping
    @RequireContentAdmin
    public ResponseEntity<BaseResult<TaskEntity>> create(@RequestBody TaskSaveDto dto,
                                                         @CurrentAdmin AdminIdentity admin) {
        return ResponseEntity.status(201).body(BaseResult.success(taskService.create(dto, admin)));
    }

    // 编辑任务
    @PutMapping("/{id}")
    @RequireContentAdmin
    public BaseResult<TaskEntity> update(@PathVariable long id, @RequestBody TaskSaveDto dto,
                                         @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(taskService.update(id, dto, admin));
    }

    // 上架
    @PostMapping("/{id}/publish")
    @RequireContentAdmin
    public BaseResult<TaskEntity> publish(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(taskService.publish(id, admin));
    }

    // 下架
    @PostMapping("/{id}/unpublish")
    @RequireContentAdmin
    public BaseResult<TaskEntity> unpublish(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(taskService.unpublish(id, admin));
    }

    // 软删除（历史领取保留，返回删除后任务数据）
    @DeleteMapping("/{id}")
    @RequireContentAdmin
    public BaseResult<TaskEntity> delete(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(taskService.delete(id, admin));
    }

    // 软删除（管理端文档契约路由，与 DELETE 等价；历史领取保留）
    @PostMapping("/{id}/delete")
    @RequireContentAdmin
    public BaseResult<TaskEntity> deleteByPost(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(taskService.delete(id, admin));
    }
}
