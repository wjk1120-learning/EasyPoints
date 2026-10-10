package com.yidian.easypoints.common.util;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.time.Instant;
import java.util.Map;

// JSON 工具（Jackson 3 / tools.jackson）：outbox/操作日志 payload 与 evidenceImages 等 JSON 列的统一入口
// 时间格式与容器 Jackson 配置保持一致（yyyy-MM-dd HH:mm:ss 东八区；读宽容兼容 ISO-Z 历史数据）
// 工具类禁止实例化
public final class JsonUtil {

    private static final ObjectMapper MAPPER = buildMapper();

    private JsonUtil() {}

    // 与容器一致的 ObjectMapper：Instant 输出 yyyy-MM-dd HH:mm:ss，读取兼容 ISO-Z
    private static ObjectMapper buildMapper() {
        SimpleModule module = new SimpleModule("easypoints-instant");
        module.addSerializer(Instant.class, new com.yidian.easypoints.common.config.JacksonConfig.BusinessInstantSerializer());
        module.addDeserializer(Instant.class, new com.yidian.easypoints.common.config.JacksonConfig.LenientInstantDeserializer());
        return JsonMapper.builder()
                .addModule(module)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .build();
    }

    // 序列化为 JSON 字符串（Jackson 3 异常均为非受检；自身 payload 序列化失败属程序缺陷，直接抛出暴露）
    public static String toJson(Object value) {
        return MAPPER.writeValueAsString(value);
    }

    // 反序列化为指定类型
    public static <T> T fromJson(String json, Class<T> type) {
        return MAPPER.readValue(json, type);
    }

    // 反序列化为泛型类型（List/Map 等复杂结构的 TypeReference 入口）
    public static <T> T fromJson(String json, TypeReference<T> type) {
        return MAPPER.readValue(json, type);
    }

    // 反序列化为 Map（payload 读取场景：字段按类型逐个取，不定义臃肿的中间类）
    public static Map<String, Object> readMap(String json) {
        return MAPPER.readValue(json, new TypeReference<>() {});
    }
}
