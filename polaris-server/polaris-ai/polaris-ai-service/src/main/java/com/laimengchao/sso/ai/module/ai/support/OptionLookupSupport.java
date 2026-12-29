package com.laimengchao.sso.ai.module.ai.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiDocTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 下拉选项的统一解析：模板字段可配置 optionsSource，从业务库只读数据实时取选项，
 * 使 AI 生成值与原业务表单下拉项保持一致（字典、人员、部门、会议室等）。
 * 新增单据只需在管理端配置字段类型与选项来源，无需改代码。
 *
 * 支持来源：
 * - dict:{typeCode}   → settings.cfg_dict_item（value/label）
 * - employees         → ehr.ehr_employee（value=employeeId，label=姓名），employees:name 则 value=姓名
 * - departments/orgs  → ehr.ehr_org_node（value=组织编码，label=组织名称），departments:id 则 value=id
 * - rooms             → polaris_meetingroom.meeting_room（value/label=会议室名）
 * - 留空 / static     → 使用字段 Schema 中的 options 静态选项
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OptionLookupSupport {

    private static final long CACHE_TTL_MS = 60_000L;
    private static final int MAX_OPTIONS = 2000;
    private static final int PROMPT_OPTION_LIMIT = 60;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final JsonSupport jsonSupport;
    private final Map<String, CachedOptions> cache = new ConcurrentHashMap<>();

    /** 解析字段的完整选项列表（label 展示名 + value 业务值）。 */
    public List<AiResponses.OptionItemVO> resolve(AiRequests.FieldDef def) {
        if (def == null) return Collections.emptyList();
        String source = normalizeSource(def.getOptionsSource());
        if (source.isEmpty() || "static".equals(source)) {
            return staticOptions(def.getOptions());
        }
        CachedOptions cached = cache.get(source);
        if (cached != null && System.currentTimeMillis() - cached.at < CACHE_TTL_MS) {
            return cached.items;
        }
        List<AiResponses.OptionItemVO> items;
        try {
            items = query(source);
        } catch (Exception e) {
            log.warn("动态下拉选项加载失败，回退静态选项：source={} {}", source, e.getMessage());
            return staticOptions(def.getOptions());
        }
        cache.put(source, new CachedOptions(items, System.currentTimeMillis()));
        return items;
    }

    /** 把模型输出归一到合法下拉展示名；无法匹配时返回空串，避免带入非法值导致原表单校验失败。 */
    public String match(String raw, List<AiResponses.OptionItemVO> items) {
        if (raw == null || raw.isBlank() || items == null || items.isEmpty()) return raw == null ? "" : raw.trim();
        String s = raw.trim().replace("“", "").replace("”", "").replace("\"", "");
        for (AiResponses.OptionItemVO item : items) {
            if (eq(s, item.getLabel()) || eq(s, item.getValue())) return item.getLabel();
        }
        String lower = s.toLowerCase(Locale.ROOT);
        for (AiResponses.OptionItemVO item : items) {
            if (item.getLabel() != null && item.getLabel().toLowerCase(Locale.ROOT).equals(lower)) return item.getLabel();
            if (item.getValue() != null && item.getValue().toLowerCase(Locale.ROOT).equals(lower)) return item.getLabel();
        }
        // 口语化简称：如「差旅」「研发部」「王明」可命中「差旅费」「晨星科技集团 / 研发部」「王明远」等唯一项
        AiResponses.OptionItemVO fuzzy = null;
        for (AiResponses.OptionItemVO item : items) {
            String label = item.getLabel() == null ? "" : item.getLabel();
            if (s.length() >= 2 && (label.contains(s) || (label.contains(" / ") && label.endsWith(" / " + s)))) {
                if (fuzzy != null && !eq(fuzzy.getLabel(), label)) return "";
                fuzzy = item;
            }
        }
        return fuzzy == null ? "" : fuzzy.getLabel();
    }

    /** 生成传给模型的字段 Schema：把动态下拉的真实选项直接写进提示词，保证模型从合法值中抽取。 */
    public String promptSchema(AiDocTemplate tpl) {
        List<AiRequests.FieldDef> defs = jsonSupport.readFields(tpl.getFieldsSchema());
        List<Map<String, Object>> out = new ArrayList<>();
        for (AiRequests.FieldDef def : defs) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("label", def.getLabel());
            m.put("type", def.getType());
            m.put("fieldKey", def.getFieldKey());
            m.put("required", Boolean.TRUE.equals(def.getRequired()));
            if (def.getDefaultValue() != null && !def.getDefaultValue().isBlank()) m.put("defaultValue", def.getDefaultValue());
            if (def.getNote() != null && !def.getNote().isBlank()) m.put("note", def.getNote());
            if ("select".equals(def.getType())) {
                List<AiResponses.OptionItemVO> items = resolve(def);
                List<String> labels = new ArrayList<>();
                for (int i = 0; i < Math.min(items.size(), PROMPT_OPTION_LIMIT); i++) {
                    labels.add(items.get(i).getLabel());
                }
                m.put("options", labels);
                if (items.size() > PROMPT_OPTION_LIMIT) {
                    m.put("optionsHint", "选项较多仅展示前" + PROMPT_OPTION_LIMIT + "项，请按用户给出的姓名/部门全称输出，系统会自动匹配");
                }
            }
            out.add(m);
        }
        try {
            return objectMapper.writeValueAsString(out);
        } catch (Exception e) {
            return tpl.getFieldsSchema();
        }
    }

    private List<AiResponses.OptionItemVO> query(String source) {
        if (source.startsWith("dict:")) {
            String typeCode = source.substring(5).trim();
            if (typeCode.isEmpty()) return Collections.emptyList();
            return map(jdbcTemplate.queryForList(
                    "SELECT value, label FROM settings.cfg_dict_item WHERE type_code = ? AND status = 1 AND deleted = 0 ORDER BY sort LIMIT " + MAX_OPTIONS,
                    typeCode), "value", "label");
        }
        if ("employees".equals(source) || "employees:name".equals(source)) {
            boolean byName = source.endsWith(":name");
            // 员工状态为生命周期编码（30 试用期 / 40 在职 / 60 已离职），与组织 status=1 不同；排除已离职即可
            return map(jdbcTemplate.queryForList(
                    "SELECT id, name FROM ehr.ehr_employee WHERE deleted = 0 AND status <> 60 ORDER BY name LIMIT " + MAX_OPTIONS),
                    byName ? "name" : "id", "name");
        }
        if ("departments".equals(source) || "orgs".equals(source)
                || "departments:id".equals(source) || "orgs:id".equals(source)) {
            boolean byId = source.endsWith(":id");
            return map(jdbcTemplate.queryForList(
                    "SELECT id, code, name FROM ehr.ehr_org_node WHERE deleted = 0 AND status = 1 ORDER BY sort LIMIT " + MAX_OPTIONS),
                    byId ? "id" : "code", "name");
        }
        if ("rooms".equals(source)) {
            return map(jdbcTemplate.queryForList(
                    "SELECT name FROM polaris_meetingroom.meeting_room WHERE deleted = 0 AND status = '可用' ORDER BY name LIMIT " + MAX_OPTIONS),
                    "name", "name");
        }
        return Collections.emptyList();
    }

    private static List<AiResponses.OptionItemVO> map(List<Map<String, Object>> rows, String valueKey, String labelKey) {
        List<AiResponses.OptionItemVO> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Object label = r.get(labelKey);
            Object value = r.get(valueKey);
            if (label == null || String.valueOf(label).isBlank()) continue;
            String v = value == null || String.valueOf(value).isBlank() ? String.valueOf(label) : String.valueOf(value);
            out.add(AiResponses.OptionItemVO.builder().label(String.valueOf(label)).value(v).build());
        }
        return out;
    }

    private static List<AiResponses.OptionItemVO> staticOptions(List<String> options) {
        List<AiResponses.OptionItemVO> out = new ArrayList<>();
        if (options == null) return out;
        for (String o : options) {
            if (StringUtils.hasText(o)) out.add(AiResponses.OptionItemVO.builder().label(o.trim()).value(o.trim()).build());
        }
        return out;
    }

    private static String normalizeSource(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean eq(String a, String b) {
        return a != null && a.equals(b);
    }

    private record CachedOptions(List<AiResponses.OptionItemVO> items, long at) {
    }
}
