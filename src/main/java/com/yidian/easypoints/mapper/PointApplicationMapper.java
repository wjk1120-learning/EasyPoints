package com.yidian.easypoints.mapper;

import com.yidian.easypoints.application.pojo.dto.ApplicationAdminQuery;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.application.pojo.vo.ApplicationVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 积分申请（point_applications）Mapper
@Mapper
public interface PointApplicationMapper {

    // 新增积分申请（幂等锁防双击产生重复 pending）
    int insert(PointApplicationEntity entity);

    // 按主键查询申请
    PointApplicationEntity selectById(@Param("id") Long id);

    // 按主键批量查询申请（申诉工单/投票 relatedLabel 组装用）
    List<PointApplicationEntity> selectByIds(@Param("ids") List<Long> ids);

    // 按主键锁行查询申请（审核事务内防重复入账）
    PointApplicationEntity selectByIdForUpdate(@Param("id") Long id);

    // 写入审核结果（状态 + 备注 + 审核人 + 审核时间）
    int updateReview(@Param("id") Long id, @Param("status") String status, @Param("reviewRemark") String reviewRemark,
                     @Param("reviewerId") Long reviewerId, @Param("reviewedAt") Instant reviewedAt);

    // 分页查询员工"我的申请"（创建倒序；status 可选）
    List<PointApplicationEntity> selectByEmployeePage(@Param("employeeId") Long employeeId, @Param("status") String status,
                                                      @Param("offset") int offset, @Param("size") int size);

    // 统计员工"我的申请"总数（同上条件）
    long countByEmployee(@Param("employeeId") Long employeeId, @Param("status") String status);

    // 分页查询管理端申请（状态/员工/createdAfter 筛选 + 辖内裁剪，创建倒序；行带员工名）
    List<ApplicationVo> selectPageAdmin(ApplicationAdminQuery query);

    // 统计管理端申请总数（同 selectPageAdmin 条件）
    long countPageAdmin(ApplicationAdminQuery query);

    // 统计待审核申请数（审核中心待办；deptIds 辖内裁剪，null=全局）
    long countPending(@Param("deptIds") List<Long> deptIds);
}
