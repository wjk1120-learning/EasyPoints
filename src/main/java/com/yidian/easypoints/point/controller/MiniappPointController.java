package com.yidian.easypoints.point.controller;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.point.pojo.vo.HallItemVo;
import com.yidian.easypoints.point.pojo.vo.HomeVo;
import com.yidian.easypoints.point.pojo.vo.LeaderboardEntryVo;
import com.yidian.easypoints.point.pojo.vo.PointRecordItemVo;
import com.yidian.easypoints.point.service.PointQueryService;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

// 员工端积分查询：明细/首页/积分大厅/大厅增量/双榜排名
@RestController
@RequestMapping("/miniapp")
@RequiredArgsConstructor
public class MiniappPointController {

    private final PointQueryService pointQueryService;

    // 本人积分明细（month 可选=全部月份分组；category=increase|decrease|manual，兼容旧参 pointsDirection）
    @GetMapping("/points/records")
    public BaseResult<Map<String, List<PointRecordItemVo>>> records(@CurrentEmployee EmployeeIdentity employee,
                                                                    @RequestParam(required = false) String month,
                                                                    @RequestParam(required = false) String category,
                                                                    @RequestParam(required = false) String pointsDirection) {
        return BaseResult.success(pointQueryService.myRecords(employee.id(), month, category, pointsDirection));
    }

    // 首页聚合（双积分卡 + 当月净变动 + 未读数 + 最近 3 条）
    @GetMapping("/home")
    public BaseResult<HomeVo> home(@CurrentEmployee EmployeeIdentity employee) {
        return BaseResult.success(pointQueryService.home(employee.id()));
    }

    // 积分大厅（降级为二级页，接口不变）
    @GetMapping("/hall")
    public BaseResult<PageResult<HallItemVo>> hall(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer pageSize,
                                                   @RequestParam(required = false) String month,
                                                   @RequestParam(required = false) String pointsDirection,
                                                   @RequestParam(required = false) String keyword) {
        return BaseResult.success(pointQueryService.hall(page, pageSize, month, pointsDirection, keyword));
    }

    // 大厅增量（since 游标；无 since 时 count=0）
    @GetMapping("/hall/unread-count")
    public BaseResult<Map<String, Object>> hallUnreadCount(@RequestParam(required = false) String since) {
        return BaseResult.success(pointQueryService.hallUnreadCount(since));
    }

    // 双榜排名（dimension=realtime|cumulative，默认 realtime；全量无分页，Top N 由前端截断）
    @GetMapping("/leaderboard")
    public BaseResult<List<LeaderboardEntryVo>> leaderboard(@RequestParam(required = false) String dimension) {
        return BaseResult.success(pointQueryService.leaderboard(dimension));
    }
}
