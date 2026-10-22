package com.yidian.easypoints.wecom.service;

import com.yidian.easypoints.common.service.WeComMessageChannel.SendResult;

import java.util.Map;
import java.util.Set;

// 企微常见 errcode 人话提示与失败分类（详表见 docs/wecom-push-reliability-plan.md 附录 A）
// 工具类禁止实例化；未命中的 errcode 不追加提示、按瞬时类处理（保守多试）
public final class WeComErrcodeHints {

    private WeComErrcodeHints() {}

    // errmsg 截断上限（fail_reason 列宽 255，留足提示与 errcode 空间）
    private static final int ERRMSG_MAX_LEN = 150;

    // 确定性失败集合：重试无意义，1 次即停等人工（不在集合内=瞬时类，含 -1 本地异常/40014 token/45009 限流/未知码）
    private static final Set<Integer> DETERMINATE = Set.of(
            40001, 40013, 40056, 60011, 60111, 81013);

    // token 失效类 errcode：作废缓存重取重试可自愈（40014 无效/42001 过期/60020 可信IP等配置变更致旧 token 作废）
    private static final Set<Integer> TOKEN_INVALID = Set.of(40014, 42001, 60020);

    // 是否 token 失效类失败（调用方应清 token 缓存重取后重试一次）
    public static boolean isTokenInvalid(int errcode) {
        return TOKEN_INVALID.contains(errcode);
    }

    private static final Map<Integer, String> HINTS = Map.of(
            40001, "secret 不正确（或与 corpid/应用不匹配）",
            40013, "corpid 无效",
            40014, "access_token 无效或过期",
            40056, "无该应用发送权限",
            60011, "无接口权限，或 agentid 与 secret 不属于同一自建应用",
            60020, "服务器出口 IP 不在应用可信 IP 白名单",
            60111, "userid 不存在",
            81013, "目标用户不在应用可见范围内",
            45009, "接口调用超过频率限制");

    // 是否瞬时类失败（退避重试有意义）；errcode=-1 为本地异常（网络/5xx），一律瞬时
    public static boolean isTransient(int errcode) {
        return !DETERMINATE.contains(errcode);
    }

    // 组装 fail_reason 文案：errcode=<code> <errmsg>（<人话提示>）
    public static String describe(SendResult result) {
        if (result == null || result.ok()) {
            return "";
        }
        return describe(result.errcode(), result.errmsg());
    }

    // 同上（通讯录/凭据链路复用）：先清洗 errmsg 噪音再截断，未命中提示表只报原始 errcode/errmsg
    public static String describe(int errcode, String errmsg) {
        String msg = cleanErrmsg(errmsg);
        if (msg.length() > ERRMSG_MAX_LEN) {
            msg = msg.substring(0, ERRMSG_MAX_LEN) + "…";
        }
        String hint = HINTS.get(errcode);
        return "errcode=" + errcode + " " + msg + (hint == null ? "" : "（" + hint + "）");
    }

    // 清洗企微 errmsg 噪音尾缀（hint 追踪串与 more info 链接），只留主句；主句尾逗号一并去掉
    private static String cleanErrmsg(String errmsg) {
        String msg = errmsg == null ? "" : errmsg;
        int cut = msg.indexOf(" hint: ");
        if (cut >= 0) {
            msg = msg.substring(0, cut);
        }
        cut = msg.indexOf(" more info at ");
        if (cut >= 0) {
            msg = msg.substring(0, cut);
        }
        return msg.endsWith(",") ? msg.substring(0, msg.length() - 1) : msg;
    }
}
