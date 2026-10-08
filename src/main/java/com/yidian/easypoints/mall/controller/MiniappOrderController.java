package com.yidian.easypoints.mall.controller;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.mall.service.OrderService;
import com.yidian.easypoints.common.response.BaseResult;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

// 员工端兑换：下单 + 我的订单（四 Tab 由前端按状态归并）
@RestController
@RequestMapping("/miniapp/orders")
@RequiredArgsConstructor
public class MiniappOrderController {

    private final OrderService orderService;

    // 下单入参
    @Data
    public static class CreateOrderDto {

        // 礼品 ID
        private Long giftId;
    }

    // 兑换下单（幂等锁防双击；仅扣实时积分）
    @PostMapping
    public ResponseEntity<BaseResult<OrderEntity>> create(@CurrentEmployee EmployeeIdentity employee,
                                                          @RequestBody CreateOrderDto dto) {
        if (dto == null || dto.getGiftId() == null) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        return ResponseEntity.status(201).body(BaseResult.success(orderService.create(employee.id(), dto.getGiftId())));
    }

    // 我的订单（创建倒序；status 可选单值）
    @GetMapping
    public BaseResult<List<OrderEntity>> myList(@CurrentEmployee EmployeeIdentity employee,
                                                @RequestParam(required = false) String status) {
        return BaseResult.success(orderService.myList(employee.id(), status));
    }
}
