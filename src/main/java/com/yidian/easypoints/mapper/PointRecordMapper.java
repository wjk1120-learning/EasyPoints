package com.yidian.easypoints.mapper;

import com.yidian.easypoints.point.pojo.dto.AdminReportQuery;
import com.yidian.easypoints.point.pojo.dto.HallQuery;
import com.yidian.easypoints.point.pojo.dto.PointRecordQuery;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.pojo.vo.HallItemVo;
import com.yidian.easypoints.point.pojo.vo.PointRecordReportVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 积分流水（point_records）Mapper
// 红线：只提供 insert/select，不写 update/delete——append-only 由代码层与触发器双重保证
@Mapper
public interface PointRecordMapper {

    // 新增积分流水（台账唯一写入路径；occurred_at 缺省由数据库补当前时间）
    int insert(PointRecordEntity entity);

    // 按主键查询流水（冲正前取原流水/申诉目标校验）
    PointRecordEntity selectById(@Param("id") Long id);

    // 按主键批量查询流水（申诉列表附带 point_record 目标详情）
    List<PointRecordEntity> selectByIds(@Param("ids") List<Long> ids);

    // 查询员工积分明细（month/category 筛选，occurred_at 倒序；每条含完整 remark）
    List<PointRecordEntity> selectByEmployee(PointRecordQuery query);

    // 查询员工最近 N 条流水（首页 recentRecords，occurred_at 倒序）
    List<PointRecordEntity> selectRecentByEmployee(@Param("employeeId") Long employeeId, @Param("limit") int limit);

    // 统计员工当月实时积分净变动（SUM(points_delta)；无流水返回 null 由调用方置 0）
    Integer selectMonthDelta(@Param("employeeId") Long employeeId,
                             @Param("monthStart") Instant monthStart, @Param("monthEnd") Instant monthEnd);

    // 统计指向原流水的冲正流水数（>0 即已被冲正，禁止重复冲正）
    int countReversalOf(@Param("originalId") Long originalId);

    // 分页查询积分大厅（occurred_at 倒序，join employees 带员工名）
    List<HallItemVo> selectHallPage(HallQuery query);

    // 统计积分大厅总数（同 selectHallPage 条件）
    long countHall(HallQuery query);

    // 统计积分大厅 since 游标之后的增量数（角标红点口径；since=null 返回全部）
    long countHallSince(@Param("since") Instant since);

    // 查询积分大厅最新一条业务发生时间（unread-count 的 latestOccurredAt；无记录返回 null）
    Instant selectHallLatestOccurredAt();

    // 分页查询管理端积分流水报表（join employees 带员工名；部门取流水快照列，occurred_at 倒序）
    List<PointRecordReportVo> selectAdminReportPage(AdminReportQuery query);

    // 统计管理端积分流水报表总数（同上条件）
    long countAdminReport(AdminReportQuery query);

    // 查询管理端积分流水报表全量行（xlsx 导出，不分页；部门同取流水快照列）
    List<PointRecordReportVo> selectAdminReportAll(AdminReportQuery query);
}
