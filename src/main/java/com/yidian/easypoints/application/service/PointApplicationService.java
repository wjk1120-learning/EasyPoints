package com.yidian.easypoints.application.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.application.pojo.dto.ApplicationCreateDto;
import com.yidian.easypoints.application.pojo.dto.ApplicationReviewDto;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.application.pojo.vo.ApplicationVo;
import com.yidian.easypoints.common.response.PageResult;

import java.time.Instant;

// 积分申请：员工自申报 + 管理端审核（通过即双积分入账）
public interface PointApplicationService {

    // 提交申请（幂等锁；分值/描述校验）
    PointApplicationEntity create(long employeeId, ApplicationCreateDto dto);

    // 我的申请分页（创建倒序）
    PageResult<PointApplicationEntity> myList(long employeeId, String status, Integer page, Integer pageSize);

    // 管理端申请分页（status/employeeId/createdAfter + 辖内裁剪；待办口径 pending）
    PageResult<ApplicationVo> adminPage(AdminIdentity admin, String status, Long employeeId, Instant createdAfter,
                                        Integer page, Integer pageSize);

    // 审核（approved → 台账 point_application 双积分入账；rejected 必填备注）
    PointApplicationEntity review(AdminIdentity admin, long id, ApplicationReviewDto dto);
}
