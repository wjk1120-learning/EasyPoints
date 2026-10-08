package com.yidian.easypoints.common.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;

// Jackson 3 时间序列化：实体时间一律 Instant，输出 ISO-8601 带 Z 的 UTC 字符串（恒含毫秒）
// 月份归组 = occurredAt 前 7 位、since 游标字符串比较均依赖此格式，不得改为时间戳
// Boot 4 的定制钩子为 JsonMapperBuilderCustomizer（Jackson 2 的 Jackson2ObjectMapperBuilderCustomizer 已移除）
@Configuration
public class JacksonConfig {

    // 2026-09-28T07:21:33.000Z（appendInstant(3) 恒输出三位毫秒，保证字典序=时间序）
    static final DateTimeFormatter ISO_INSTANT_MILLIS =
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendInstant(3).toFormatter();

    // 注册到容器 ObjectMapper（拦截器 401 手写响应也复用同一实例，防格式漂移）
    @Bean
    public JsonMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule("easypoints-instant");
            module.addSerializer(Instant.class, new InstantMillisSerializer());
            builder.addModule(module);
        };
    }

    // Instant → ISO-Z 恒含毫秒（Jackson 3：SerializerProvider 更名 SerializationContext；public 供 JsonUtil 复用）
    public static class InstantMillisSerializer extends ValueSerializer<Instant> {
        @Override
        public void serialize(Instant value, JsonGenerator gen, SerializationContext context) {
            gen.writeString(ISO_INSTANT_MILLIS.format(value));
        }
    }
}
