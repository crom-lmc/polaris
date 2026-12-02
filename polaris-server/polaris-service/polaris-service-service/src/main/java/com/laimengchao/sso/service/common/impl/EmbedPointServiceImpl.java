package com.laimengchao.sso.service.common.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.service.common.EmbedPointService;
import com.laimengchao.sso.settings.client.api.EmbedPointApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 埋点读取：兼容裸值 true/false 与 {"enabled":true} 两种写法；异常一律回落默认值。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmbedPointServiceImpl implements EmbedPointService {

    public static final String APPROVAL_ENABLED = "service.approval.enabled";
    public static final boolean DEFAULT_APPROVAL_ENABLED = false;

    private final EmbedPointApi embedPointApi;
    private final ObjectMapper objectMapper;

    @Override
    public boolean approvalEnabled() {
        return bool(APPROVAL_ENABLED, DEFAULT_APPROVAL_ENABLED);
    }

    @Override
    public int number(String code, int defaultValue) {
        String value = raw(code);
        if (value == null) return defaultValue;
        try {
            JsonNode node = objectMapper.readTree(value);
            return node.isNumber() ? node.asInt() : Integer.parseInt(node.asText().trim());
        } catch (Exception e) {
            log.warn("解析 service 埋点 {} 的值 {} 失败，使用默认值 {}：{}", code, value, defaultValue, e.getMessage());
            return defaultValue;
        }
    }

    @Override
    public String raw(String code) {
        try {
            var resp = embedPointApi.get(code);
            if (resp == null || !resp.ok() || resp.getData() == null
                    || resp.getData().getValue() == null || resp.getData().getValue().isBlank()) {
                log.warn("读取 service 埋点 {} 失败或为空，使用内置默认值", code);
                return null;
            }
            return resp.getData().getValue().trim();
        } catch (Exception e) {
            log.warn("读取 service 埋点 {} 异常，使用内置默认值：{}", code, e.getMessage());
            return null;
        }
    }

    private boolean bool(String code, boolean defaultValue) {
        String value = raw(code);
        if (value == null) return defaultValue;
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        try {
            JsonNode node = objectMapper.readTree(value);
            if (node.isBoolean()) return node.asBoolean();
            if (node.isTextual()) return Boolean.parseBoolean(node.asText());
            if (node.isObject()) {
                String simple = code.substring(code.lastIndexOf('.') + 1);
                JsonNode hit = node.has(simple) ? node.get(simple) : node.get("enabled");
                if (hit != null) return hit.asBoolean(defaultValue);
            }
        } catch (Exception e) {
            log.warn("解析 service 埋点 {} 的值 {} 失败，使用默认值 {}：{}", code, value, defaultValue, e.getMessage());
        }
        return defaultValue;
    }
}
