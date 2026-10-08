package com.yidian.easypoints.appeal.service;

import com.yidian.easypoints.appeal.pojo.dto.AppealCreateDto;
import com.yidian.easypoints.appeal.pojo.dto.AppealReviewDto;
import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.appeal.pojo.vo.AppealVo;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.PageResult;

import java.time.Instant;

// 申诉：员工提交（四类目标+一次性）+ 管理端两阶段审核
public interface AppealService {

    // 提交申诉（目标合法性/状态/重复校验）
    AppealEntity create(long employeeId, AppealCreateDto dto);

    // 我的申诉分页（创建倒序，含两阶段处理进度与结果）
    PageResult<AppealEntity> myList(long employeeId, String status, Integer page, Integer pageSize);

    // 管理端申诉分页（行内含员工名；point_record 目标附带完整流水对象）
    PageResult<AppealVo> adminPage(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                                   Integer page, Integer pageSize);

    // 两阶段审核（stage 与状态机映射；每次审核写日志 + 通知）
    AppealEntity review(AdminIdentity admin, long id, AppealReviewDto dto);
}
