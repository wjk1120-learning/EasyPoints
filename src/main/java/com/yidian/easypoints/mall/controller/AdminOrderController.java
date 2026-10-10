package com.yidian.easypoints.mall.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.mall.pojo.dto.OrderStatusDto;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.mall.pojo.vo.OrderVo;
import com.yidian.easypoints.mall.service.OrderService;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.common.util.TimeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

// 管理端订单审核（部门裁剪；createdAfter 角标增量口径，createdBefore 时间范围上界）
@RestController
@RequestMapping("/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;

    // 订单分页（status/employeeId/时间开区间 createdAfter/createdBefore）
    @GetMapping
    public BaseResult<PageResult<OrderVo>> page(@CurrentAdmin AdminIdentity admin,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) Long employeeId,
                                                @RequestParam(required = false) String createdAfter,
                                                @RequestParam(required = false) String createdBefore,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(orderService.adminPage(admin, status, employeeId,
                parseInstant(createdAfter), parseInstant(createdBefore), page, pageSize));
    }

    // 订单状态流转（驳回/取消必填备注且退分+回补库存）
    @PostMapping("/{id}/status")
    public BaseResult<OrderEntity> changeStatus(@CurrentAdmin AdminIdentity admin, @PathVariable long id,
                                                @RequestBody OrderStatusDto dto) {
        return BaseResult.success(orderService.changeStatus(admin, id, dto));
    }

    // 时间参数解析（ISO-Z 或 yyyy-MM-dd HH:mm[:ss]；空串放行；非法值 400 而非 500）
    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return TimeUtil.parseInstant(value);
        } catch (Exception e) {
            throw BusinessException.badRequest("参数格式不合法");
        }
    }
}
