package com.yidian.easypoints.task.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.task.pojo.dto.TaskSaveDto;
import com.yidian.easypoints.task.pojo.dto.TaskSubmitDto;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import com.yidian.easypoints.task.pojo.vo.AdminTaskDetailVo;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import com.yidian.easypoints.task.pojo.vo.TaskVo;
import com.yidian.easypoints.common.response.PageResult;

// 任务模块：管理端任务 CRUD/上下架/软删除 + 员工端大厅/领取/提交/我的任务
// 领取范围：departmentIds 空=全员可领；指定部门=范围内可领（范围外可见但不可领）
// 限员：maxClaimers 空=不限；先到先得，占用口径=领取状态≠rejected（驳回自动释放名额）
public interface TaskService {

    // 管理端任务分页（含 deleted）
    PageResult<TaskEntity> adminPage(String status, Integer page, Integer pageSize);

    // 管理端任务详情（编辑回显：Task 行 + 部门范围 ID/名称）
    AdminTaskDetailVo adminDetail(long id);

    // 新建任务
    TaskEntity create(TaskSaveDto dto, AdminIdentity admin);

    // 编辑任务
    TaskEntity update(long id, TaskSaveDto dto, AdminIdentity admin);

    // 上架
    TaskEntity publish(long id, AdminIdentity admin);

    // 下架
    TaskEntity unpublish(long id, AdminIdentity admin);

    // 软删除（status=deleted，历史领取保留；同样返回删除前任务数据）
    TaskEntity delete(long id, AdminIdentity admin);

    // 员工端任务大厅（scope=all 可领取任务+个人视角状态 / mine 我领取过的；status=open|记录状态）
    PageResult<TaskVo> miniappList(long employeeId, String scope, Integer page, Integer pageSize);

    // 领取任务（不可领取 404 任务不存在或已下架；重复领取 400）→ 返回更新后的任务行（status=in_progress）
    TaskVo claim(long employeeId, long taskId);

    // 我的任务分页（行内带任务快照，含已下架/删除任务历史）
    PageResult<TaskClaimVo> myClaims(long employeeId, String status, Integer page, Integer pageSize);

    // 提交成果（仅本人且 in_progress 可提交；按领取记录 ID；状态置 pending_review）
    TaskClaimEntity submit(long employeeId, long claimId, TaskSubmitDto dto);

    // 按任务 ID 提交成果（小程序契约路由：定位本人该任务的领取记录；content 必填非空）→ 返回任务行（status=pending_review）
    TaskVo submitByTask(long employeeId, long taskId, TaskSubmitDto dto);
}
