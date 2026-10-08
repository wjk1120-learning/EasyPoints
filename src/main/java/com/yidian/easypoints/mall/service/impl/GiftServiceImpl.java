package com.yidian.easypoints.mall.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.service.UploadStorage;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mall.enums.GiftStatus;
import com.yidian.easypoints.mall.pojo.dto.GiftSaveDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mall.service.GiftService;
import com.yidian.easypoints.mapper.GiftMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

// 礼品管理实现：增删改/上下架/封面上传均写操作日志（gift.* action）
@Service
@RequiredArgsConstructor
public class GiftServiceImpl implements GiftService {

    private final GiftMapper giftMapper;

    private final UploadStorage uploadStorage;

    private final OperationLogMapper operationLogMapper;

    // 全量礼品
    @Override
    public List<GiftEntity> list() {
        return giftMapper.selectAll();
    }

    // 上架礼品
    @Override
    public List<GiftEntity> listActive() {
        return giftMapper.selectActive();
    }

    // 新建礼品
    @Override
    @Transactional
    public GiftEntity create(GiftSaveDto dto, AdminIdentity admin) {
        validate(dto);
        GiftEntity gift = new GiftEntity();
        applySave(gift, dto);
        gift.setStatus(dto.getStatus() == null ? GiftStatus.ACTIVE.getCode() : dto.getStatus());
        giftMapper.insert(gift);
        log("gift.created", admin, Map.of("gift", gift));
        return gift;
    }

    // 编辑礼品
    @Override
    @Transactional
    public GiftEntity update(long id, GiftSaveDto dto, AdminIdentity admin) {
        GiftEntity existing = requireGift(id);
        validate(dto);
        applySave(existing, dto);
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        giftMapper.update(existing);
        log("gift.updated", admin, Map.of("gift", existing));
        return giftMapper.selectById(id);
    }

    // 上架
    @Override
    @Transactional
    public GiftEntity publish(long id, AdminIdentity admin) {
        requireGift(id);
        giftMapper.updateStatus(id, GiftStatus.ACTIVE.getCode());
        log("gift.published", admin, Map.of("giftId", id));
        return giftMapper.selectById(id);
    }

    // 下架
    @Override
    @Transactional
    public GiftEntity unpublish(long id, AdminIdentity admin) {
        requireGift(id);
        giftMapper.updateStatus(id, GiftStatus.INACTIVE.getCode());
        log("gift.unpublished", admin, Map.of("giftId", id));
        return giftMapper.selectById(id);
    }

    // 上传封面（校验+存储+更新 URL，三步同事务语义由调用方保证）
    @Override
    @Transactional
    public GiftEntity uploadCover(long id, MultipartFile file, AdminIdentity admin) {
        requireGift(id);
        String url = uploadStorage.storeGiftCover(id, file);
        giftMapper.updateCoverUrl(id, url);
        log("gift.cover_uploaded", admin, Map.of("giftId", id, "coverImageUrl", url));
        return giftMapper.selectById(id);
    }

    // 参数校验（附录：礼品参数不合法）
    private void validate(GiftSaveDto dto) {
        if (dto == null || dto.getName() == null || dto.getName().isBlank()
                || dto.getPointsCost() == null || dto.getPointsCost() <= 0
                || dto.getStock() == null || dto.getStock() < 0
                || (dto.getStatus() != null && GiftStatus.fromCode(dto.getStatus()) == null)
                || (dto.getLimitPerUser() != null && dto.getLimitPerUser() <= 0)) {
            throw BusinessException.badRequest("礼品参数不合法");
        }
    }

    // 保存字段拷贝（封面 URL 不在编辑入参范围）
    private void applySave(GiftEntity gift, GiftSaveDto dto) {
        gift.setName(dto.getName().trim());
        gift.setPointsCost(dto.getPointsCost());
        gift.setStock(dto.getStock());
        gift.setLimitPerUser(dto.getLimitPerUser());
    }

    // 礼品存在性校验
    private GiftEntity requireGift(long id) {
        GiftEntity gift = giftMapper.selectById(id);
        if (gift == null) {
            throw BusinessException.notFound("礼品不存在");
        }
        return gift;
    }

    // 写操作日志
    private void log(String action, AdminIdentity admin, Object payload) {
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction(action);
        log.setPayload(JsonUtil.toJson(payload));
        operationLogMapper.insert(log);
    }
}
