package com.yidian.easypoints.common.config;

import com.yidian.easypoints.common.util.TimeUtil;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

import java.time.Instant;

// Jackson 3 时间序列化：实体时间一律 Instant，输出 yyyy-MM-dd HH:mm:ss（东八区，管理端文档契约）
// 月份归组与 since 游标由服务端按业务时区（TimeUtil）计算，定宽格式保证字典序=时间序
// Boot 4 的定制钩子为 JsonMapperBuilderCustomizer（Jackson 2 的 Jackson2ObjectMapperBuilderCustomizer 已移除）
@Configuration
public class JacksonConfig {

    // 注册到容器 ObjectMapper（拦截器 401 手写响应也复用同一实例，防格式漂移）
    @Bean
    public JsonMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule("easypoints-instant");
            module.addSerializer(Instant.class, new BusinessInstantSerializer());
            module.addDeserializer(Instant.class, new LenientInstantDeserializer());
            builder.addModule(module);
        };
    }

    // Instant → yyyy-MM-dd HH:mm:ss（东八区；Jackson 3：SerializerProvider 更名 SerializationContext；public 供 JsonUtil 复用）
    public static class BusinessInstantSerializer extends ValueSerializer<Instant> {
        @Override
        public void serialize(Instant value, JsonGenerator gen, SerializationContext context) {
            gen.writeString(TimeUtil.formatDateTime(value));
        }
    }

    // 宽容反序列化：ISO-Z（兼容历史数据）或 yyyy-MM-dd HH:mm[:ss] / yyyy-MM-dd（业务时区）
    public static class LenientInstantDeserializer extends ValueDeserializer<Instant> {
        @Override
        public Instant deserialize(JsonParser p, DeserializationContext ctxt) {
            String text = p.getString();
            if (text == null || text.isBlank()) {
                return null;
            }
            return TimeUtil.parseInstant(text);
        }
    }
}
