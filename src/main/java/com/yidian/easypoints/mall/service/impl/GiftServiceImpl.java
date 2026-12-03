package com.yidian.easypoints.mall.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.service.UploadStorage;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mall.enums.GiftStatus;
import com.yidian.easypoints.mall.pojo.dto.GiftSaveDto;
import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import com.yidian.easypoints.mall.service.GiftService;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.GiftMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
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

    // 名称唯一冲突文案（管理端文档契约：范围含已下架礼品）
    private static final String MSG_NAME_EXISTS = "礼品名称已存在（含已下架礼品）";

    private final GiftMapper giftMapper;

    private final OrderMapper orderMapper;

    private final UploadStorage uploadStorage;

    private final OperationLogMapper operationLogMapper;

    private final EmployeeMapper employeeMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    private final RedisLockService redisLockService;

    // 管理端礼品分页（page/pageSize 均不传时返回全量——小表口径，管理端文档契约）
    @Override
    public PageResult<GiftEntity> page(Integer page, Integer pageSize) {
        Integer offset = null;
        Integer size = null;
        if (page != null || pageSize != null) {
            PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
            offset = window.offset();
            size = window.pageSize();
        }
        return PageResult.of(giftMapper.countAll(), giftMapper.selectAllPaged(offset, size));
    }

    // 上架礼品
    @Override
    public List<GiftEntity> listActive() {
        return giftMapper.selectActive();
    }

    // 新建礼品（stock 可缺省为 0；名称唯一含已下架，并发竞态由 uk_gifts_name 兜底）
    @Override
    @Transactional
    public GiftEntity create(GiftSaveDto dto, AdminIdentity admin) {
        validate(dto);
        requireNameAbsent(dto.getName().trim(), null);
        GiftEntity gift = new GiftEntity();
        applySave(gift, dto);
        gift.setStock(dto.getStock() == null ? 0 : dto.getStock());
        gift.setStatus(dto.getStatus() == null ? GiftStatus.ACTIVE.getCode() : dto.getStatus());
        try {
            giftMapper.insert(gift);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw BusinessException.badRequest(MSG_NAME_EXISTS);
        }
        log("gift.created", admin, Map.of("gift", gift));
        return gift;
    }

    // 编辑礼品（不覆盖库存：编辑是"读-改-写"旧值覆盖，与并发兑换扣减会互相丢失更新；
    // 库存变更一律走 adjustStock 相对增减）
    @Override
    @Transactional
    public GiftEntity update(long id, GiftSaveDto dto, AdminIdentity admin) {
        GiftEntity existing = requireGift(id);
        validate(dto);
        requireNameAbsent(dto.getName().trim(), id);
        applySave(existing, dto);
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        try {
            giftMapper.update(existing);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw BusinessException.badRequest(MSG_NAME_EXISTS);
        }
        log("gift.updated", admin, Map.of("gift", existing));
        return giftMapper.selectById(id);
    }

    // 调整库存（相对增减：正=补货、负=减库存；原子条件更新防负库存，与下单行锁路径不冲突）
    @Override
    @Transactional
    public GiftEntity adjustStock(long id, Integer delta, AdminIdentity admin) {
        requireGift(id);
        if (delta == null || delta == 0) {
            throw BusinessException.badRequest("库存调整值必须为非零数字");
        }
        if (giftMapper.adjustStock(id, delta) == 0) {
            throw BusinessException.badRequest("调整后库存不能为负");
        }
        GiftEntity updated = giftMapper.selectById(id);
        log("gift.stock_adjusted", admin, Map.of("giftId", id, "delta", delta, "stock", updated.getStock()));
        return updated;
    }

    // 上架
    @Override
    @Transactional
    public GiftEntity publish(long id, AdminIdentity admin) {
        GiftEntity gift = requireGift(id);
        giftMapper.updateStatus(id, GiftStatus.ACTIVE.getCode());
        log("gift.published", admin, Map.of("giftId", id));
        // 全员广播：商品上架通知全体在职员工（幂等锁防双击/重试重复广播；Redis 故障放行退化）
        if (redisLockService.tryAcquire("easypoints:idem:broadcast:gift:" + id, 10)) {
            broadcastAllActive("gift_published", Map.of(
                    "giftId", id,
                    "giftName", gift.getName(),
                    "pointsCost", gift.getPointsCost()));
        }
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

    // 删除礼品（零订单物理删除清库；已有兑换订单拒绝——订单历史需可追溯，仅可下架。
    // 锁行查询与下单同锁礼品行：删除事务提交后并发下单读到不到礼品自然失败，无删除瞬间下单竞态）
    @Override
    @Transactional
    public GiftEntity delete(long id, AdminIdentity admin) {
        GiftEntity gift = giftMapper.selectByIdForUpdate(id);
        if (gift == null) {
            throw BusinessException.notFound("礼品不存在");
        }
        if (orderMapper.countByGiftId(id) > 0) {
            throw BusinessException.badRequest("该礼品已有历史兑换记录，仅可下架，不能删除");
        }
        giftMapper.deleteById(id);
        log("gift.deleted", admin, Map.of("giftId", id, "name", gift.getName()));
        return gift;
    }

    // 参数校验（附录：礼品参数不合法；stock 可空，非空时必须非负；description 可空，≤500 字）
    private void validate(GiftSaveDto dto) {
        if (dto == null || dto.getName() == null || dto.getName().isBlank()
                || dto.getPointsCost() == null || dto.getPointsCost() <= 0
                || (dto.getStock() != null && dto.getStock() < 0)
                || (dto.getStatus() != null && GiftStatus.fromCode(dto.getStatus()) == null)
                || (dto.getLimitPerUser() != null && dto.getLimitPerUser() <= 0)
                || (dto.getDescription() != null && dto.getDescription().length() > 500)) {
            throw BusinessException.badRequest("礼品参数不合法");
        }
    }

    // 保存字段拷贝（封面 URL 不在编辑入参范围；库存不在编辑范围——仅新建与 adjustStock）
    private void applySave(GiftEntity gift, GiftSaveDto dto) {
        gift.setName(dto.getName().trim());
        gift.setPointsCost(dto.getPointsCost());
        gift.setLimitPerUser(dto.getLimitPerUser());
        gift.setDescription(normalizeDescription(dto.getDescription()));
    }

    // 描述归一化：null/空白 → null（空串不入库，两端按「有无 description」判断展示）
    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    // 礼品存在性校验
    private GiftEntity requireGift(long id) {
        GiftEntity gift = giftMapper.selectById(id);
        if (gift == null) {
            throw BusinessException.notFound("礼品不存在");
        }
        return gift;
    }

    // 名称唯一校验（范围含已下架礼品；编辑排除自身）
    private void requireNameAbsent(String name, Long excludeId) {
        if (giftMapper.countByName(name, excludeId) > 0) {
            throw BusinessException.badRequest(MSG_NAME_EXISTS);
        }
    }

    // 写操作日志
    private void log(String action, AdminIdentity admin, Object payload) {
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction(action);
        log.setPayload(JsonUtil.toJson(payload));
        operationLogMapper.insert(log);
    }

    // 全员广播：全体在职员工逐人入队 outbox（调用方事务内提交；派发由 outbox worker 异步进行）
    private void broadcastAllActive(String type, Map<String, Object> payload) {
        String json = JsonUtil.toJson(payload);
        for (Long employeeId : employeeMapper.selectActiveIds()) {
            MessageOutboxEntity outbox = new MessageOutboxEntity();
            outbox.setEmployeeId(employeeId);
            outbox.setType(type);
            outbox.setPayload(json);
            outbox.setStatus("pending");
            outbox.setRetryCount(0);
            messageOutboxMapper.insert(outbox);
        }
    }
}
