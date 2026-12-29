package com.laimengchao.sso.ai.module.ai.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 模板字段 Schema 与核对提示的 JSON 序列化/反序列化（避免引入新依赖）。 */
@Component
@RequiredArgsConstructor
public class JsonSupport {

    private final ObjectMapper objectMapper;

    public String write(Object value) {
        if (value == null) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "[]";
        }
    }

    public List<String> readStrings(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<String> list = objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public List<AiRequests.FieldDef> readFields(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<AiRequests.FieldDef> list = objectMapper.readValue(json, new TypeReference<List<AiRequests.FieldDef>>() {
            });
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public List<String> splitKeywords(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ArrayList<>();
        }
        List<String> out = new ArrayList<>();
        for (String part : raw.split("[,，;；]")) {
            String s = part.trim();
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    /** 兼容 JSON 数组（页面保存）与逗号分隔纯文本（初始化种子）两种关键词存储格式。 */
    public List<String> readKeywords(String raw) {
        List<String> json = readStrings(raw);
        return json.isEmpty() ? splitKeywords(raw) : json;
    }
}
