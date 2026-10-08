package com.yidian.easypoints.mapper;

import com.yidian.easypoints.notification.pojo.entity.AdminSeenEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 管理端角标已读（admin_seen）Mapper
@Mapper
public interface AdminSeenMapper {

    // 记录/刷新某类工单的已看时间（存在则更新为当前时间）
    int upsert(@Param("adminId") Long adminId, @Param("badgeKey") String badgeKey);

    // 查询管理员全部已看时间（mark-seen 响应组装）
    List<AdminSeenEntity> selectByAdminId(@Param("adminId") Long adminId);
}
