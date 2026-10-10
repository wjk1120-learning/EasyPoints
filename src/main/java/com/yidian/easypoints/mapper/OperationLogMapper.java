package com.yidian.easypoints.mapper;

import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 操作日志（operation_logs）Mapper
// 红线：只提供 insert/select，不写 update/delete——永久留存由代码层与触发器双重保证
@Mapper
public interface OperationLogMapper {

    // 新增操作日志（各业务动作同事务写入；payload 为业务快照 JSON）
    int insert(OperationLogEntity entity);

    // 分页查询操作日志（id 倒序=创建倒序；action/actorId/type 六类分类/创建时间开区间 (after,before) 可选筛选）
    List<OperationLogEntity> selectPage(@Param("action") String action, @Param("actorId") String actorId,
                                        @Param("type") String type,
                                        @Param("createdAfter") Instant createdAfter,
                                        @Param("createdBefore") Instant createdBefore,
                                        @Param("offset") int offset, @Param("size") int size);

    // 统计操作日志总数（同上条件）
    long countPage(@Param("action") String action, @Param("actorId") String actorId,
                   @Param("type") String type,
                   @Param("createdAfter") Instant createdAfter, @Param("createdBefore") Instant createdBefore);
}
