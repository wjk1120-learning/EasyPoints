package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.common.response.BaseResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 健康检查（公开）：MySQL 可达性 + 连接目标回显
@RestController
@RequiredArgsConstructor
public class HealthController {

    // JDBC URL 中提取主机与端口（回显部署目标，便于多环境排查）
    private static final Pattern HOST_PORT = Pattern.compile("//([^/:]+):(\\d+)");

    private final JdbcTemplate jdbcTemplate;

    // 数据源连接串（解析 mysqlHost/mysqlPort 回显）
    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    // 健康检查（MySQL 不可达时 ok=false）
    @GetMapping("/health")
    public BaseResult<Map<String, Object>> health() {
        boolean dbOk;
        try {
            dbOk = Boolean.TRUE.equals(jdbcTemplate.queryForObject("select 1", Boolean.class));
        } catch (Exception e) {
            dbOk = false;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ok", dbOk);
        data.put("service", "easy-points-api");
        data.put("driver", "mysql");
        Matcher matcher = HOST_PORT.matcher(datasourceUrl == null ? "" : datasourceUrl);
        if (matcher.find()) {
            data.put("mysqlHost", matcher.group(1));
            data.put("mysqlPort", matcher.group(2));
        } else {
            data.put("mysqlHost", "unknown");
            data.put("mysqlPort", "unknown");
        }
        data.put("db", dbOk ? "ok" : "error");
        return BaseResult.success(data);
    }
}
