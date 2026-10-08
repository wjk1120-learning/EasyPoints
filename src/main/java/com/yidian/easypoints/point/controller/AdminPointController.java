package com.yidian.easypoints.point.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.point.pojo.dto.MonthlyBatchDto;
import com.yidian.easypoints.point.pojo.dto.PointAdjustmentDto;
import com.yidian.easypoints.point.pojo.dto.ReversalDto;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.service.PointAdminService;
import com.yidian.easypoints.common.response.BaseResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 管理端积分操作（积分流水不注册任何 PUT/DELETE 路由：未注册路径一律 404）
@RestController
@RequestMapping("/admin/points")
@RequiredArgsConstructor
public class AdminPointController {

    private final PointAdminService pointAdminService;

    // 单笔奖惩（备注必填；type=penalty 时输入正数按负数计入）
    @PostMapping("/adjustment")
    public ResponseEntity<BaseResult<PointRecordEntity>> adjust(@CurrentAdmin AdminIdentity admin,
                                                                @RequestBody PointAdjustmentDto dto) {
        return ResponseEntity.status(201).body(BaseResult.success(pointAdminService.adjust(admin, dto)));
    }

    // 月度批量录分（统一备注+单人覆盖；任一条失败整体回滚）
    @PostMapping("/monthly-batch")
    public ResponseEntity<BaseResult<List<PointRecordEntity>>> monthlyBatch(@CurrentAdmin AdminIdentity admin,
                                                                           @RequestBody MonthlyBatchDto dto) {
        return ResponseEntity.status(201).body(BaseResult.success(pointAdminService.monthlyBatch(admin, dto)));
    }

    // 冲正（新增反向流水；原流水保持不变）
    @PostMapping("/{recordId}/reverse")
    public ResponseEntity<BaseResult<PointRecordEntity>> reverse(@CurrentAdmin AdminIdentity admin,
                                                                 @PathVariable long recordId,
                                                                 @RequestBody ReversalDto dto) {
        return ResponseEntity.status(201).body(BaseResult.success(
                pointAdminService.reverse(admin, recordId, dto == null ? null : dto.getRemark())));
    }
}
