package com.yidian.easypoints.mall.controller;

import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mall.service.GiftService;
import com.yidian.easypoints.common.response.BaseResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 员工端礼品列表（仅上架；库存 0 由前端置灰）
@RestController
@RequestMapping("/miniapp/mall")
@RequiredArgsConstructor
public class MiniappMallController {

    private final GiftService giftService;

    // 上架礼品列表
    @GetMapping("/gifts")
    public BaseResult<List<GiftEntity>> listActive() {
        return BaseResult.success(giftService.listActive());
    }
}
