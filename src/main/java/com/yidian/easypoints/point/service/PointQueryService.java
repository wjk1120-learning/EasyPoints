package com.yidian.easypoints.point.service;

import com.yidian.easypoints.point.pojo.vo.HallItemVo;
import com.yidian.easypoints.point.pojo.vo.HomeVo;
import com.yidian.easypoints.point.pojo.vo.LeaderboardEntryVo;
import com.yidian.easypoints.point.pojo.vo.PointRecordItemVo;
import com.yidian.easypoints.common.response.PageResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;

// 员工端积分查询：明细（按月分组）、首页聚合、积分大厅、大厅增量、双榜排名
public interface PointQueryService {

    // 本人积分明细（month/category 筛选；返回按月分组、月内 occurredAt 倒序，键为 YYYY-MM 降序）
    Map<String, List<PointRecordItemVo>> myRecords(long employeeId, String month, String category, String pointsDirection);

    // 首页聚合（员工档案 + 双积分 + 当月净变动 + 未读数 + 最近 3 条流水）
    HomeVo home(long employeeId);

    // 积分大厅分页（仅 manual/monthly/reversal 来源；备注/员工名模糊）
    PageResult<HallItemVo> hall(Integer page, Integer pageSize, String month, String pointsDirection, String keyword);

    // 大厅增量（since 游标可空；无 since 时 count=0）
    Map<String, Object> hallUnreadCount(String since);

    // 双榜排名（dimension=realtime|cumulative，默认 realtime；过滤 inactive，全量无分页）
    List<LeaderboardEntryVo> leaderboard(String dimension);
}
