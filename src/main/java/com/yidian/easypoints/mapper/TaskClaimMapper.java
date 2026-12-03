package com.yidian.easypoints.mapper;

import com.yidian.easypoints.task.pojo.dto.TaskClaimAdminQuery;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimCountVo;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 任务领取/提交/审核（task_claims）Mapper
// 红线：uk_claim_task_employee 冲突由服务层捕获转 400 已领取过该任务
@Mapper
public interface TaskClaimMapper {

    // 新增任务领取（主键回填；一人一任务仅一次）
    int insert(TaskClaimEntity entity);

    // 按主键查询领取记录
    TaskClaimEntity selectById(@Param("id") Long id);

    // 按主键批量查询领取记录（join tasks 带 taskName；申诉 targetSummary / 投票 relatedLabel 组装用）
    List<TaskClaimVo> selectVoByIds(@Param("ids") List<Long> ids);

    // 按主键锁行查询领取记录（审核事务内防重复入账）
    TaskClaimEntity selectByIdForUpdate(@Param("id") Long id);

    // 按主键 + 员工查询领取记录（提交前校验仅本人）
    TaskClaimEntity selectByIdAndEmployee(@Param("id") Long id, @Param("employeeId") Long employeeId);

    // 按任务 + 员工查询领取记录（小程序按任务 ID 提交成果：定位本人该任务的记录）
    TaskClaimEntity selectByTaskAndEmployee(@Param("taskId") Long taskId, @Param("employeeId") Long employeeId);

    // 按员工 + 任务集合查询领取记录（员工端大厅行个人视角状态组装）
    List<TaskClaimEntity> selectByEmployeeAndTaskIds(@Param("employeeId") Long employeeId,
                                                     @Param("taskIds") List<Long> taskIds);

    // 查询员工在给定任务集合中已领取（任意状态）的任务 ID（任务大厅 claimedByMe 派生）
    List<Long> selectClaimedTaskIds(@Param("employeeId") Long employeeId, @Param("taskIds") List<Long> taskIds);

    // 统计任务有效领取数（占用名额口径：状态≠rejected，驳回自动释放；领取事务锁任务行后调用）
    long countActiveByTaskId(@Param("taskId") Long taskId);

    // 批量统计任务有效领取数（员工端大厅 claimedCount 组装；同上占用口径）
    List<TaskClaimCountVo> countActiveByTaskIds(@Param("taskIds") List<Long> taskIds);

    // 员工提交成果（状态置 submitted + 文字与佐证图片）
    int updateSubmit(@Param("id") Long id, @Param("submittedText") String submittedText,
                     @Param("evidenceImages") String evidenceImages);

    // 写入审核结果（状态 + 备注 + 审核人 + 审核时间）
    int updateReview(@Param("id") Long id, @Param("status") String status, @Param("reviewRemark") String reviewRemark,
                     @Param("reviewerId") Long reviewerId, @Param("reviewedAt") Instant reviewedAt);

    // 分页查询员工"我的任务"（创建倒序；status 可选；行内带任务快照）
    List<TaskClaimVo> selectByEmployeePage(@Param("employeeId") Long employeeId, @Param("status") String status,
                                           @Param("offset") int offset, @Param("size") int size);

    // 统计员工"我的任务"总数（同上条件）
    long countByEmployee(@Param("employeeId") Long employeeId, @Param("status") String status);

    // 分页查询管理端任务领取（状态/员工/createdAfter 筛选 + 辖内裁剪，创建倒序）
    List<TaskClaimVo> selectPageAdmin(TaskClaimAdminQuery query);

    // 统计管理端任务领取总数（同 selectPageAdmin 条件）
    long countPageAdmin(TaskClaimAdminQuery query);

    // 统计待审核任务提交数（审核中心待办；deptIds 辖内裁剪，null=全局）
    long countSubmitted(@Param("deptIds") List<Long> deptIds);

    // 查询任务领取导出行（xlsx；同列表筛选 status/员工/时间开区间 + 辖内裁剪，创建倒序，不分页）
    List<TaskClaimVo> selectExportRows(TaskClaimAdminQuery query);
}
