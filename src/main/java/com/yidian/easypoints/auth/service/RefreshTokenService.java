package com.yidian.easypoints.auth.service;

import com.yidian.easypoints.auth.pojo.vo.TokenPairVo;

import java.util.List;

// 刷新令牌白名单服务：签发/旋转（泄露检测）/撤销联动（登出、改密、离职）
public interface RefreshTokenService {

    // 旋转结果：新令牌对 + 主体（调用方按需附加档案）
    record RotationResult(TokenPairVo tokens, String subjectType, long subjectId) {}

    // 登录签发：新 family + 首个 refresh（行内记录本族当前活跃 access jti）
    TokenPairVo issueForLogin(String subjectType, long subjectId, String role, String ip);

    // 刷新旋转：旧串标记 replaced；已替换串再次使用=疑似窃取 → 撤销整个 family 强制重登
    // 无效/过期/已撤销/泄露 → 401 刷新令牌无效或已过期
    RotationResult rotate(String refreshTokenRaw);

    // 登出双保险：撤本 refresh family + 当前 access jti 入 Redis 黑名单（立即失效）
    // 黑名单写失败抛 500（防"假退出"）；rawRefresh 可空（仅拉黑 access）
    void logout(String subjectType, String rawAccessToken, String rawRefreshToken);

    // 按主体撤销全部 family（改密/离职联动），返回已拉黑的 access jti 数量
    int revokeAllFamilies(String subjectType, long subjectId);
}
