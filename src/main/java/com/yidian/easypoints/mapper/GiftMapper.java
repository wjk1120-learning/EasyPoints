package com.yidian.easypoints.mapper;

import com.yidian.easypoints.mall.pojo.entity.GiftEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 礼品（gifts）Mapper
@Mapper
public interface GiftMapper {

    // 新增礼品（主键回填）
    int insert(GiftEntity entity);

    // 修改礼品（动态更新非空传入字段；id 不可改；不含库存）
    int update(GiftEntity entity);

    // 库存相对增减（原子条件更新，调整后不能为负；0 行=礼品不存在或将为负）
    int adjustStock(@Param("id") Long id, @Param("delta") int delta);

    // 修改礼品上下架状态（active/inactive）
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    // 更新礼品封面 URL（封面上传后）
    int updateCoverUrl(@Param("id") Long id, @Param("coverImageUrl") String coverImageUrl);

    // 按主键删除礼品（物理删除；仅零订单礼品允许，引用检查在 service 层锁行后进行）
    int deleteById(@Param("id") Long id);

    // 按主键查询礼品
    GiftEntity selectById(@Param("id") Long id);

    // 统计同名礼品数（名称唯一校验：范围含已下架；excludeId 非空时编辑排除自身）
    long countByName(@Param("name") String name, @Param("excludeId") Long excludeId);

    // 按主键锁行查询礼品（下单/退分事务内防超兑、防并发回补）
    GiftEntity selectByIdForUpdate(@Param("id") Long id);

    // 更新礼品库存（锁行后的绝对值覆盖；仅下单/退分事务内调用）
    int updateStock(@Param("id") Long id, @Param("stock") int stock);

    // 分页查询全部礼品（管理端全量含 inactive；size 为 null 时全量）
    List<GiftEntity> selectAllPaged(@Param("offset") Integer offset, @Param("size") Integer size);

    // 查询上架礼品（员工端仅 status=active）
    List<GiftEntity> selectActive();

    // 统计礼品总数（dashboard giftCount，全局口径）
    long countAll();
}
