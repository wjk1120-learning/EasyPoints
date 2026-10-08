package com.yidian.easypoints.mapper;

import com.yidian.easypoints.vote.pojo.dto.VoteAdminQuery;
import com.yidian.easypoints.vote.pojo.entity.VoteEntity;
import com.yidian.easypoints.vote.pojo.vo.VoteListItemVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 投票定义（votes）Mapper：状态为派生值不落列，筛选用 SQL CASE 按时间窗计算
@Mapper
public interface VoteMapper {

    // 新增投票（主键回填；选项/参与人由专用 Mapper 批量写入）
    int insert(VoteEntity entity);

    // 按主键查询投票
    VoteEntity selectById(@Param("id") Long id);

    // 修改投票（动态更新标题/描述/起止时间；vote_type 不可改由服务层校验）
    int update(VoteEntity entity);

    // 手动关闭投票（置 closed_at；关闭后员工不可提交）
    int updateClosedAt(@Param("id") Long id, @Param("closedAt") Instant closedAt);

    // 回填到点通知标记（VoteNotifyTask 推送后回填，防重复推送）
    int updateNotifiedAt(@Param("id") Long id, @Param("notifiedAt") Instant notifiedAt);

    // 分页查询管理端投票（keyword/派生状态筛选，创建倒序；行带参与数/提交数/创建人）
    List<VoteListItemVo> selectPageAdmin(VoteAdminQuery query);

    // 统计管理端投票总数（同上条件）
    long countPageAdmin(VoteAdminQuery query);

    // 查询到点待通知投票（start_at<=now 且未通知且未关闭，限量批处理）
    List<VoteEntity> selectNotifyCandidates(@Param("now") Instant now, @Param("limit") int limit);
}
