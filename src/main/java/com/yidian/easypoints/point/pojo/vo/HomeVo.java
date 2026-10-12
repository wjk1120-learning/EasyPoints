package com.yidian.easypoints.point.pojo.vo;

import com.yidian.easypoints.common.pojo.vo.EmployeeVo;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

// 员工首页聚合（双积分卡 + 当月净变动 + 未读数 + 最近 3 条流水）
@Data
@AllArgsConstructor
public class HomeVo {

    // 员工档案
    private EmployeeVo employee;

    // 实时积分（可用余额）
    private int pointsBalance;

    // 实际积分（终身累计；小程序契约别名 actualPoints 口径）
    private int cumulativePoints;

    // 实际积分（小程序契约字段，=cumulativePoints）
    private int actualPoints;

    // 当月实时积分净变动（Σ points_delta）
    private int monthDelta;

    // 未读消息数（口径排除 failed）
    private long unreadMessages;

    // 最近 3 条积分变动（occurredAt 倒序）
    private List<PointRecordEntity> recentRecords;
}
