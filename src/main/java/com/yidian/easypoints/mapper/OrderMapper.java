package com.yidian.easypoints.mapper;

import com.yidian.easypoints.mall.pojo.dto.OrderAdminQuery;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.mall.pojo.vo.OrderVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 兑换订单（orders）Mapper
@Mapper
public interface OrderMapper {

    // 新增订单（主键回填；礼品名/积分为下单快照）
    int insert(OrderEntity entity);

    // 按主键查询订单
    OrderEntity selectById(@Param("id") Long id);

    // 按主键批量查询订单（申诉工单 targetSummary 组装用）
    List<OrderEntity> selectByIds(@Param("ids") List<Long> ids);

    // 按主键锁行查询订单（审核状态流转事务内防重复退分）
    OrderEntity selectByIdForUpdate(@Param("id") Long id);

    // 查询员工本人订单（创建倒序；status 可选单值筛选）
    List<OrderEntity> selectByEmployee(@Param("employeeId") Long employeeId, @Param("status") String status);

    // 分页查询管理端订单（状态/员工/createdAfter 筛选 + 辖内裁剪，创建倒序；行带员工名）
    List<OrderVo> selectPage(OrderAdminQuery query);

    // 统计管理端订单总数（同 selectPage 条件）
    long countPage(OrderAdminQuery query);

    // 更新订单状态与审核备注（状态机流转）
    int updateStatus(@Param("id") Long id, @Param("status") String status, @Param("reviewRemark") String reviewRemark);

    // 统计员工对某礼品的有效订单数（status NOT IN rejected/cancelled；单人限兑校验）
    int countActiveByEmployeeAndGift(@Param("employeeId") Long employeeId, @Param("giftId") Long giftId);

    // 统计某礼品的全部订单数（含所有状态；礼品删除前的引用检查——有订单历史即不可删）
    long countByGiftId(@Param("giftId") Long giftId);

    // 统计待审核订单数（审核中心待办；deptIds 辖内裁剪，null=全局）
    long countPendingReview(@Param("deptIds") List<Long> deptIds);

    // 查询订单导出行（xlsx；同列表筛选 status/员工/时间开区间 + 辖内裁剪，创建倒序，不分页；行带员工名）
    List<OrderVo> selectExportRows(OrderAdminQuery query);
}
