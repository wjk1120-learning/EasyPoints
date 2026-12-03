package com.yidian.easypoints.mall.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.annotation.RequireContentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.mall.pojo.dto.GiftSaveDto;
import com.yidian.easypoints.mall.pojo.dto.GiftStockAdjustDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mall.service.GiftService;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

// 管理端礼品管理（内容管理类接口，department_admin 403 无权操作礼品）
@RestController
@RequestMapping("/admin/mall/gifts")
@RequiredArgsConstructor
public class AdminGiftController {

    private final GiftService giftService;

    // 礼品列表（含 inactive；PageResult 包装，不传分页时 rows 为全量——小表口径，管理端文档契约）
    @GetMapping
    @RequireContentAdmin(msg = "无权操作礼品")
    public BaseResult<PageResult<GiftEntity>> page(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(giftService.page(page, pageSize));
    }

    // 新建礼品
    @PostMapping
    @RequireContentAdmin(msg = "无权操作礼品")
    public ResponseEntity<BaseResult<GiftEntity>> create(@RequestBody GiftSaveDto dto,
                                                         @CurrentAdmin AdminIdentity admin) {
        return ResponseEntity.status(201).body(BaseResult.success(giftService.create(dto, admin)));
    }

    // 编辑礼品
    @PutMapping("/{id}")
    @RequireContentAdmin(msg = "无权操作礼品")
    public BaseResult<GiftEntity> update(@PathVariable long id, @RequestBody GiftSaveDto dto,
                                         @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(giftService.update(id, dto, admin));
    }

    // 上架
    @PostMapping("/{id}/publish")
    @RequireContentAdmin(msg = "无权操作礼品")
    public BaseResult<GiftEntity> publish(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(giftService.publish(id, admin));
    }

    // 下架
    @PostMapping("/{id}/unpublish")
    @RequireContentAdmin(msg = "无权操作礼品")
    public BaseResult<GiftEntity> unpublish(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(giftService.unpublish(id, admin));
    }

    // 调整库存（`{delta}` 相对增减：正=补货、负=减库存；编辑接口不覆盖库存）
    @PostMapping("/{id}/stock")
    @RequireContentAdmin(msg = "无权操作礼品")
    public BaseResult<GiftEntity> adjustStock(@PathVariable long id,
                                              @RequestBody GiftStockAdjustDto dto,
                                              @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(giftService.adjustStock(id, dto == null ? null : dto.getDelta(), admin));
    }

    // 上传封面（multipart 字段名 file）
    @PostMapping("/{id}/cover")
    @RequireContentAdmin(msg = "无权操作礼品")
    public BaseResult<GiftEntity> uploadCover(@PathVariable long id,
                                              @RequestParam("file") MultipartFile file,
                                              @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(giftService.uploadCover(id, file, admin));
    }

    // 删除礼品（零订单物理删除；已有兑换订单 400 仅可下架）
    @PostMapping("/{id}/delete")
    @RequireContentAdmin(msg = "无权操作礼品")
    public BaseResult<GiftEntity> delete(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(giftService.delete(id, admin));
    }
}
