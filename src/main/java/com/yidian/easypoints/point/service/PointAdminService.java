package com.yidian.easypoints.point.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.point.pojo.dto.MonthlyBatchDto;
import com.yidian.easypoints.point.pojo.dto.PointAdjustmentDto;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;

import java.util.List;

// 管理端积分操作：单笔奖惩、月度批量录分、冲正
public interface PointAdminService {

    // 单笔奖惩（备注必填；仅辖内员工）
    PointRecordEntity adjust(AdminIdentity admin, PointAdjustmentDto dto);

    // 月度批量录分（统一备注+单人覆盖；事务前一次 IN 查询批量校验辖属，任一越权整体 403；任一条失败整体回滚）
    List<PointRecordEntity> monthlyBatch(AdminIdentity admin, MonthlyBatchDto dto);

    // 冲正（新增反向流水，原流水保持不变；冲正流水不可再冲正、同流水不可重复冲正）
    PointRecordEntity reverse(AdminIdentity admin, long recordId, String remark);
}
