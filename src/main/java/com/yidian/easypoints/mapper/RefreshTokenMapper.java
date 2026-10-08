package com.yidian.easypoints.mapper;

import com.yidian.easypoints.auth.pojo.entity.RefreshTokenEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 刷新令牌白名单（refresh_tokens）Mapper：旋转/撤销/泄露检测全在此表；本表允许物理 DELETE 清理过期行
@Mapper
public interface RefreshTokenMapper {

    // 新增刷新令牌（登录/旋转发放；明文不入库，只存 SHA-256 哈希）
    int insert(RefreshTokenEntity entity);

    // 按令牌哈希查询（刷新校验唯一入口）
    RefreshTokenEntity selectByTokenHash(@Param("tokenHash") String tokenHash);

    // 标记已被旋转替代（条件更新：仅 replaced_at 为空时生效，返回 0 表示并发重用）
    int markReplaced(@Param("id") Long id, @Param("replacedAt") Instant replacedAt);

    // 撤销单条令牌（条件更新：仅未撤销时生效）
    int revokeById(@Param("id") Long id, @Param("revokedAt") Instant revokedAt);

    // 撤销整个会话族（泄露检测/登出撤族）
    int revokeByFamilyId(@Param("familyId") Long familyId, @Param("revokedAt") Instant revokedAt);

    // 按主体撤销全部会话族（改密/离职联动）
    int revokeBySubject(@Param("subjectType") String subjectType, @Param("subjectId") Long subjectId,
                        @Param("revokedAt") Instant revokedAt);

    // 查询会话族当前活跃的 access jti（撤族时据此写 Redis 黑名单使 access 立即失效）
    List<String> selectActiveAccessJtisByFamilyId(@Param("familyId") Long familyId);

    // 查询主体全部会话族当前活跃的 access jti（改密/离职拉黑）
    List<String> selectActiveAccessJtisBySubject(@Param("subjectType") String subjectType,
                                                 @Param("subjectId") Long subjectId);

    // 清理过期/已撤销行（每日定时；全库唯一允许物理 DELETE 的表）
    int deleteExpiredAndRevoked(@Param("cutoff") Instant cutoff);
}
