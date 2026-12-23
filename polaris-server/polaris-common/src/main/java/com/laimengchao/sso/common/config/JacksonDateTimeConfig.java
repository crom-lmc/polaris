package com.laimengchao.sso.common.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 统一放宽 LocalDateTime 入参格式：兼容前端/脚本常见的「空格分隔」与 MySQL 逗号毫秒格式，
 * 避免因「2027-01-01 00:00:00」这类合法时间写法触发 500 JSON 反序列化异常。
 * <p>
 * 仍拒绝无法明确解析为日期时间的字符串（如纯时间「22:54」），由全局异常处理器返回 400。
 * 所有启动类 scanBasePackages 包含 com.laimengchao.sso.common 的 Spring MVC 服务自动生效。
 */
@Configuration(proxyBeanMethods = false)
public class JacksonDateTimeConfig {

    private static final List<DateTimeFormatter> DATE_TIME_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss,SSS"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    );

    private static final List<DateTimeFormatter> DATE_ONLY_FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer flexibleLocalDateTime() {
        return builder -> builder.postConfigurer(mapper -> {
            JavaTimeModule module = new JavaTimeModule();
            module.addDeserializer(LocalDateTime.class, new FlexibleLocalDateTimeDeserializer());
            mapper.registerModule(module);
        });
    }

    static class FlexibleLocalDateTimeDeserializer extends StdDeserializer<LocalDateTime> {

        FlexibleLocalDateTimeDeserializer() {
            super(LocalDateTime.class);
        }

        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            String value = text.trim();
            for (DateTimeFormatter formatter : DATE_TIME_FORMATTERS) {
                try {
                    return LocalDateTime.parse(value, formatter);
                } catch (DateTimeParseException ignored) {
                    // 尝试下一种格式
                }
            }
            for (DateTimeFormatter formatter : DATE_ONLY_FORMATTERS) {
                try {
                    return LocalDate.parse(value, formatter).atStartOfDay();
                } catch (DateTimeParseException ignored) {
                    // 尝试下一种格式
                }
            }
            throw InvalidFormatException.from(p, "无法解析为日期时间，支持 yyyy-MM-dd HH:mm:ss 或 ISO 格式",
                    text, LocalDateTime.class);
        }
    }
}
