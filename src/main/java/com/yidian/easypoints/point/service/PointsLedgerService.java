package com.yidian.easypoints.point.service;

import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;

// 积分台账：全系统唯一积分入账口（后端设计 5.1 八步算法）
// 任何模块产生积分变动都必须经 post()——锁行、落流水、动余额、记日志、入 outbox 同事务完成
public interface PointsLedgerService {

    // 入账（事务边界；调用方为 Controller 直接触达的 Service 方法或其外层事务）
    PointRecordEntity post(LedgerInput input);
}
