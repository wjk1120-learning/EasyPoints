package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.service.WeComMessageChannel;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.service.WeComApiException;
import com.yidian.easypoints.wecom.service.WeComClient;
import com.yidian.easypoints.wecom.service.WeComErrcodeHints;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 企微开放接口客户端实现：errcode 失败抛带 errcode/errmsg/人话提示的业务异常（网络异常只带 e.getMessage()），不落凭据
@Slf4j
@Service
@RequiredArgsConstructor
public class WeComClientImpl implements WeComClient {

    // 企微 API 基址
    private static final String BASE_URL = "https://qyapi.weixin.qq.com/cgi-bin";

    private final WeComProperties props;

    private final RestClient restClient = RestClient.create();

    // 直调 gettoken（真实凭据未配置时直接返回 null）
    @Override
    public String fetchAccessToken() {
        if (!props.configured()) {
            return null;
        }
        try {
            String body = restClient.get()
                    .uri(BASE_URL + "/gettoken?corpid={corpId}&corpsecret={secret}",
                            props.getCorpId(), props.getCorpSecret())
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            requireOk("获取企微 access_token 失败", result);
            if (result.get("access_token") != null) {
                return String.valueOf(result.get("access_token"));
            }
            log.warn("企微 gettoken 失败: errcode={}, errmsg={}", result.get("errcode"), result.get("errmsg"));
            throw apiError("获取企微 access_token 失败", result);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("企微 gettoken 异常: {}", e.getMessage());
            throw new BusinessException(502, "获取企微 access_token 失败：网络异常 " + e.getMessage());
        }
    }

    // 免登 code 换 userid（/cgi-bin/auth/getuserinfo）
    @Override
    public String code2user(String accessToken, String code) {
        try {
            String body = restClient.get()
                    .uri(BASE_URL + "/auth/getuserinfo?access_token={token}&code={code}", accessToken, code)
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            Object userid = result.get("userid");
            if (userid != null) {
                return String.valueOf(userid);
            }
            log.warn("企微 code2user 失败: errcode={}, errmsg={}", result.get("errcode"), result.get("errmsg"));
            return null;
        } catch (Exception e) {
            log.warn("企微 code2user 异常: {}", e.getMessage());
            return null;
        }
    }

    // 拉取全部部门树（/cgi-bin/department/list，含根部门 id=1）
    @Override
    public List<WecomDepartment> listDepartments(String accessToken) {
        try {
            String body = restClient.get()
                    .uri(BASE_URL + "/department/list?access_token={token}", accessToken)
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            requireOk("拉取企微部门失败", result);
            Object rows = result.get("department");
            if (!(rows instanceof List<?> departmentList)) {
                log.warn("企微 department/list 失败: errcode={}, errmsg={}", result.get("errcode"), result.get("errmsg"));
                throw apiError("拉取企微部门失败", result);
            }
            List<WecomDepartment> departments = new ArrayList<>(departmentList.size());
            for (Object row : departmentList) {
                if (row instanceof Map<?, ?> map
                        && map.get("id") instanceof Number id
                        && map.get("name") instanceof String name) {
                    long parentId = map.get("parentid") instanceof Number number ? number.longValue() : 0;
                    departments.add(new WecomDepartment(id.longValue(), name, parentId));
                }
            }
            return departments;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("企微 department/list 异常: {}", e.getMessage());
            throw new BusinessException(502, "拉取企微部门失败：网络异常 " + e.getMessage());
        }
    }

    // 拉取指定部门及全部子部门成员（/cgi-bin/user/list + fetch_child=1）
    @Override
    public List<WecomUser> listDepartmentUsers(String accessToken, long departmentId) {
        try {
            String body = restClient.get()
                    .uri(BASE_URL + "/user/list?access_token={token}&department_id={deptId}&fetch_child=1",
                            accessToken, departmentId)
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            requireOk("拉取企微成员失败", result);
            Object rows = result.get("userlist");
            if (!(rows instanceof List<?> userList)) {
                log.warn("企微 user/list 失败: errcode={}, errmsg={}", result.get("errcode"), result.get("errmsg"));
                throw apiError("拉取企微成员失败", result);
            }
            List<WecomUser> users = new ArrayList<>(userList.size());
            for (Object row : userList) {
                if (!(row instanceof Map<?, ?> map) || !(map.get("userid") instanceof String userid)) {
                    continue;
                }
                String name = map.get("name") instanceof String s ? s : null;
                long mainDepartment = map.get("main_department") instanceof Number number ? number.longValue() : 0;
                List<Long> departments = new ArrayList<>();
                if (map.get("department") instanceof List<?> deptIds) {
                    for (Object deptId : deptIds) {
                        if (deptId instanceof Number number) {
                            departments.add(number.longValue());
                        }
                    }
                }
                users.add(new WecomUser(userid, name, mainDepartment, departments));
            }
            return users;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("企微 user/list 异常: {}", e.getMessage());
            throw new BusinessException(502, "拉取企微成员失败：网络异常 " + e.getMessage());
        }
    }

    // 企微响应 errcode 非 0 即失败：部分错误响应仍带空业务字段（如 60011 时 userlist=[]），不显式校验会被误判为「拉到 0 条」
    private void requireOk(String action, Map<String, Object> result) {
        if (result.get("errcode") instanceof Number number && number.intValue() != 0) {
            throw apiError(action, result);
        }
    }

    // 企微返回非 0 errcode 时组装 502 业务异常：errcode/errmsg + 人话提示（详见 WeComErrcodeHints），不再静默吞错
    private WeComApiException apiError(String action, Map<String, Object> result) {
        int errcode = result.get("errcode") instanceof Number number ? number.intValue() : -1;
        String errmsg = result.get("errmsg") == null ? "" : String.valueOf(result.get("errmsg"));
        return new WeComApiException(errcode, action + "：" + WeComErrcodeHints.describe(errcode, errmsg));
    }

    // 发送应用文本消息（msgtype=text）；返回企微 errcode/errmsg 供死信归因
    @Override
    public WeComMessageChannel.SendResult sendMessage(String accessToken, String toWecomUserId, String content) {
        try {
            String body = restClient.post()
                    .uri(BASE_URL + "/message/send?access_token={token}", accessToken)
                    .body(Map.of(
                            "touser", toWecomUserId,
                            "msgtype", "text",
                            "agentid", props.getAgentId(),
                            "text", Map.of("content", content)))
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            Object errcode = result.get("errcode");
            boolean ok = errcode instanceof Number number && number.intValue() == 0;
            int code = errcode instanceof Number number ? number.intValue() : -1;
            if (!ok) {
                log.warn("企微消息发送失败: errcode={}, errmsg={}", code, result.get("errmsg"));
                return WeComMessageChannel.SendResult.fail(code, String.valueOf(result.get("errmsg")));
            }
            return WeComMessageChannel.SendResult.success();
        } catch (Exception e) {
            log.warn("企微消息发送异常: {}", e.getMessage());
            return WeComMessageChannel.SendResult.fail(-1, e.getMessage());
        }
    }
}
