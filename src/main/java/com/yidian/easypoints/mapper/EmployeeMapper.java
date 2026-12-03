package com.yidian.easypoints.mapper;

import com.yidian.easypoints.common.pojo.dto.EmployeePageQuery;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.pojo.vo.EmployeeVo;
import com.yidian.easypoints.point.pojo.vo.LeaderboardRowVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

// 员工（employees）Mapper
// 红线：updateBalances 仅 PointsLedgerService 调用（余额只随流水变动，恒等式见数据库设计 5.3）
@Mapper
public interface EmployeeMapper {

    // 按主键查询员工
    EmployeeEntity selectById(@Param("id") Long id);

    // 按主键批量查询员工（日志/统计富化用）
    List<EmployeeEntity> selectByIds(@Param("ids") Collection<Long> ids);

    // 按企微 UserId 查询员工（免登 code2user 后换员工）
    EmployeeEntity selectByWecomUserId(@Param("wecomUserId") String wecomUserId);

    // 按主钥锁行查询员工（事务内入账/兑换前置；仅台账与下单路径调用）
    EmployeeEntity selectByIdForUpdate(@Param("id") Long id);

    // 双积分余额原子累加（仅 PointsLedgerService 在入账事务内调用）
    int updateBalances(@Param("id") Long id, @Param("pointsDelta") int pointsDelta,
                       @Param("cumulativeDelta") int cumulativeDelta);

    // 新增员工（通讯录同步 upsert 的插入分支；status=active、双积分 0）
    int insertEmployee(EmployeeEntity entity);

    // 更新员工姓名与部门（通讯录同步 upsert 的更新分支）
    int updateContact(@Param("id") Long id, @Param("name") String name, @Param("departmentId") Long departmentId);

    // 更新在职状态（通讯录同步：离职/移出可见范围置 inactive、回归名单重新激活）
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    // 查询全部员工联系条目（通讯录同步差异计算用）
    List<EmployeeEntity> selectAllContacts();

    // 在职员工 ID 列表（全员广播与规则更新通知的接收人范围）
    List<Long> selectActiveIds();

    // 分页查询员工（keyword 姓名模糊/部门/状态筛选 + 辖内裁剪，创建倒序；行带 departmentName）
    List<EmployeeVo> selectPage(EmployeePageQuery query);

    // 分页查询员工总数（同 selectPage 条件）
    long countPage(EmployeePageQuery query);

    // 实时积分榜（过滤 inactive，points_balance 降序；行带部门名，points=实时积分）
    List<LeaderboardRowVo> selectLeaderboardByBalance();

    // 实际积分榜（过滤 inactive，cumulative_points 降序；points=实际积分）
    List<LeaderboardRowVo> selectLeaderboardByCumulative();

    // 按辖内部门统计在岗员工数（dashboard employeeCount；仅 active；deptIds=null 全局）
    long countByScope(@Param("deptIds") List<Long> deptIds);

    // 查询员工导出行（xlsx；同列表筛选 keyword/部门/状态 + 辖内裁剪，创建倒序，不分页；行带部门名）
    List<EmployeeVo> selectExportRows(EmployeePageQuery query);

    // 查询全员积分汇总导出行（xlsx 定稿口径；辖内裁剪，累计积分倒序）
    List<EmployeeVo> selectPointsSummaryRows(EmployeePageQuery query);
}
