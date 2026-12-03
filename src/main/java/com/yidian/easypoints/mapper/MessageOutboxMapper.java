package com.yidian.easypoints.mapper;

import com.yidian.easypoints.notification.pojo.dto.OutboxAdminQuery;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.notification.pojo.vo.OutboxTypeCountVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 消息 outbox（message_outbox）Mapper：认领-派发-重试状态机 + 通知中心已读
@Mapper
public interface MessageOutboxMapper {

    // 新增消息（各业务动作同事务入队；派发异步进行）
    int insert(MessageOutboxEntity entity);

    // 按主键查询消息
    MessageOutboxEntity selectById(@Param("id") Long id);

    // 按主键批量查询消息（派发批次读取 payload）
    List<MessageOutboxEntity> selectByIds(@Param("ids") List<Long> ids);

    // 分页查询员工消息（id 倒序；unreadOnly=true 时仅 read_at IS NULL）
    List<MessageOutboxEntity> selectByEmployeePage(@Param("employeeId") Long employeeId,
                                                   @Param("unreadOnly") boolean unreadOnly,
                                                   @Param("offset") int offset, @Param("size") int size);

    // 统计员工消息总数（同上条件）
    long countByEmployee(@Param("employeeId") Long employeeId, @Param("unreadOnly") boolean unreadOnly);

    // 统计员工未读数（read_at IS NULL；failed 对员工可见即计，未读/已读口径三处统一）
    long countUnread(@Param("employeeId") Long employeeId);

    // 标记单条已读（仅本人且未读时生效，返回 0 视为消息不存在）
    int markRead(@Param("id") Long id, @Param("employeeId") Long employeeId, @Param("readAt") Instant readAt);

    // 标记全部已读（返回更新条数；failed 可见即可读，与单条已读口径一致）
    int markAllRead(@Param("employeeId") Long employeeId, @Param("readAt") Instant readAt);

    // 回收超时 processing 行（updated_at < cutoff → pending；worker 每轮先执行）
    int updateRecoverTimeouts(@Param("cutoff") Instant cutoff);

    // 认领待派发行（FOR UPDATE SKIP LOCKED：pending 且未达尝试上限且退避时间已到，按 id 升序限量；须在事务内调用）
    List<Long> selectClaimableIds(@Param("maxAttempts") int maxAttempts, @Param("now") Instant now,
                                  @Param("limit") int limit);

    // 批量置为 processing（认领标记）
    int updateStatusProcessing(@Param("ids") List<Long> ids);

    // 限流中止本轮：未派发的 processing 行回 pending（next_retry_at 不动，下一轮立即可再认领）
    int updateStatusPendingBack(@Param("ids") List<Long> ids);

    // 派发成功（置 sent，清空失败原因与退避时间）
    int updateDispatchSuccess(@Param("id") Long id);

    // 派发失败（回写由 Java 层按 errcode 分类决定：nextStatus=pending 退避再试 / failed 等人工）
    int updateDispatchFailure(@Param("id") Long id, @Param("nextStatus") String nextStatus,
                              @Param("nextRetryAt") Instant nextRetryAt, @Param("failReason") String failReason);

    // 人工重试单条（→ pending；重置计数、失败原因与退避时间，否则退避期/达上限的消息不会再被认领）
    int updateRetryOne(@Param("id") Long id);

    // 批量重试 failed（可选 type/employeeId 过滤；deptIds 辖内裁剪；同步重置计数、失败原因与退避时间；返回更新条数）
    int updateRetryFailed(@Param("type") String type, @Param("employeeId") Long employeeId,
                          @Param("deptIds") List<Long> deptIds);

    // 分页查询管理端 outbox（状态/类型/员工筛选 + 辖内裁剪，id 倒序）
    List<MessageOutboxEntity> selectPageAdmin(OutboxAdminQuery query);

    // 统计管理端 outbox 总数（同上条件）
    long countPageAdmin(OutboxAdminQuery query);

    // 按类型聚合计数（meta 接口；GROUP BY 在 SQL 完成）
    List<OutboxTypeCountVo> selectTypeCounts();

    // 按状态计数（meta 接口：待处理失败数）
    long countByStatus(@Param("status") String status);
}
