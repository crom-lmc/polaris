package com.laimengchao.sso.settings.module.approval.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.settings.module.approval.service.EntityDataClient;
import com.laimengchao.sso.settings.module.approval.service.ValueSourceService;
import com.laimengchao.sso.settings.module.dict.service.DictService;
import com.laimengchao.sso.settings.module.dict.vo.DictItemVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 值域查询实现：字典读本服务 DictService，主数据走 EntityDataClient 跨库。
 * <p>
 * 两类来源的返回口径统一为 value/label；任何一端失败都退化成空列表（配置期下拉空着，
 * 用户能看见；详情期显示原编码，不白屏），MUST NOT 把对端抖动放大成配置/审批故障。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ValueSourceServiceImpl implements ValueSourceService {

    private static final int MAX_LIMIT = 100;

    private final DictService dictService;
    private final EntityDataClient entityDataClient;
    private final ObjectMapper objectMapper;

    @Override
    public JsonNode dictTypes(String keyword) {
        return objectMapper.valueToTree(dictService.listTypes(keyword));
    }

    @Override
    public JsonNode entityApps() {
        return objectMapper.valueToTree(entityDataClient.availableApps());
    }

    @Override
    public JsonNode entityTables(String appCode) {
        return entityDataClient.tables(appCode);
    }

    @Override
    public JsonNode entityColumns(String appCode, String table) {
        return entityDataClient.columns(appCode, table);
    }

    @Override
    public List<OptionItem> options(JsonNode source, String keyword, String values, int limit) {
        if (source == null || source.isNull()) {
            return List.of();
        }
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        String kind = source.path("kind").asText("");
        if ("DICT".equalsIgnoreCase(kind)) {
            return dictOptions(source.path("dictType").asText(""), keyword, values, size);
        }
        if ("ENTITY".equalsIgnoreCase(kind)) {
            JsonNode entity = source.get("entity");
            if (entity == null || entity.isNull()) {
                return List.of();
            }
            return entityOptions(entity, keyword, values, size);
        }
        return List.of();
    }

    /** 字典：按 values 反查时保留停用项（标 label 后缀），按 keyword 时只出启用项 */
    private List<OptionItem> dictOptions(String typeCode, String keyword, String values, int limit) {
        if (typeCode == null || typeCode.isBlank()) {
            return List.of();
        }
        boolean byValues = values != null && !values.isBlank();
        List<DictItemVO> items;
        try {
            items = byValues
                    ? dictService.listItems(typeCode, true)
                    : dictService.internalItems(typeCode);
        } catch (Exception ex) {
            log.warn("字典值域读取失败：typeCode={} {}", typeCode, ex.getMessage());
            return List.of();
        }
        List<OptionItem> out = new ArrayList<>();
        if (byValues) {
            List<String> wanted = split(values);
            for (String v : wanted) {
                items.stream().filter(i -> v.equals(i.getValue())).findFirst().ifPresent(i -> {
                    String label = i.getLabel() == null ? v : i.getLabel();
                    if (i.getStatus() != null && i.getStatus() == 0) {
                        label = label + "（已停用）";
                    }
                    out.add(new OptionItem(i.getValue(), label));
                });
                if (out.size() >= limit) {
                    break;
                }
            }
        } else {
            String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
            for (DictItemVO i : items) {
                if (!kw.isEmpty() && (i.getLabel() == null || !i.getLabel().toLowerCase(Locale.ROOT).contains(kw))
                        && (i.getValue() == null || !i.getValue().toLowerCase(Locale.ROOT).contains(kw))) {
                    continue;
                }
                out.add(new OptionItem(i.getValue(), i.getLabel() == null ? i.getValue() : i.getLabel()));
                if (out.size() >= limit) {
                    break;
                }
            }
        }
        return out;
    }

    /** 主数据：按 appCode 路由到对应业务库的 /internal/entity/options/** */
    private List<OptionItem> entityOptions(JsonNode entity, String keyword, String values, int limit) {
        String appCode = entity.path("appCode").asText("");
        String table = entity.path("table").asText("");
        String valueField = entity.path("valueField").asText("");
        String labelField = entity.path("labelField").asText("");
        if (appCode.isBlank() || table.isBlank() || valueField.isBlank() || labelField.isBlank()) {
            return List.of();
        }
        String keywordField = entity.path("keywordField").asText("");
        if (keywordField.isBlank()) {
            keywordField = labelField;
        }
        JsonNode data;
        try {
            if (values != null && !values.isBlank()) {
                data = entityDataClient.optionsByValues(appCode, table, valueField, labelField, values);
            } else {
                data = entityDataClient.options(appCode, table, valueField, keywordField, keyword, limit);
            }
        } catch (Exception ex) {
            log.warn("主数据值域读取失败：appCode={} table={} {}", appCode, table, ex.getMessage());
            return List.of();
        }
        List<OptionItem> out = new ArrayList<>();
        if (data != null && data.isArray()) {
            for (JsonNode n : data) {
                out.add(new OptionItem(n.path("value").asText(""), n.path("label").asText("")));
            }
        }
        return out;
    }

    private static List<String> split(String values) {
        List<String> out = new ArrayList<>();
        if (values == null) {
            return out;
        }
        for (String p : values.split(",")) {
            String v = p.trim();
            if (!v.isEmpty()) {
                out.add(v);
            }
        }
        return out;
    }

}
