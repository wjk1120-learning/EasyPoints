package com.yidian.easypoints.mall.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.mall.pojo.dto.GiftSaveDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

// 礼品管理（@RequireContentAdmin 由控制器注解落实，department_admin 403）
public interface GiftService {

    // 管理端礼品分页（含 inactive；page/pageSize 均不传时返回全量——小表口径，与员工列表一致）
    PageResult<GiftEntity> page(Integer page, Integer pageSize);

    // 上架礼品（员工端仅 active；库存 0 由前端置灰）
    List<GiftEntity> listActive();

    // 新建礼品（参数不合法 400；stock 可缺省为 0）
    GiftEntity create(GiftSaveDto dto, AdminIdentity admin);

    // 编辑礼品（不存在 404；不覆盖库存）
    GiftEntity update(long id, GiftSaveDto dto, AdminIdentity admin);

    // 调整库存（相对增减：正=补货、负=减库存；调整值非零 400、调整后为负 400、不存在 404）
    GiftEntity adjustStock(long id, Integer delta, AdminIdentity admin);

    // 上架
    GiftEntity publish(long id, AdminIdentity admin);

    // 下架
    GiftEntity unpublish(long id, AdminIdentity admin);

    // 上传封面（仅图片；返回更新后的礼品）
    GiftEntity uploadCover(long id, MultipartFile file, AdminIdentity admin);

    // 删除礼品（零订单物理删除；已有兑换订单 400 仅可下架——订单历史需可追溯；不存在 404）
    GiftEntity delete(long id, AdminIdentity admin);
}
