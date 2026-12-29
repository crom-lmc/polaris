package com.laimengchao.sso.ai.module.ai.support;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 把权限标签中的组织编码转换为组织显示名称；仅用于展示，ACL 过滤仍基于编码。 */
@Slf4j
@Component
public class OrgNameSupport {

    private static final Pattern ORG_CODE = Pattern.compile("XC[A-Za-z0-9]{4,}");
    private static final String ORG_SQL = "SELECT code, name FROM ehr.ehr_org_node WHERE deleted = 0";

    private final JdbcTemplate jdbcTemplate;
    private final AtomicReference<Map<String, String>> codeToName = new AtomicReference<>(Map.of());
    private final AtomicReference<Map<String, List<String>>> nameToCodes = new AtomicReference<>(Map.of());

    public OrgNameSupport(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        refresh();
    }

    @Scheduled(fixedDelayString = "PT5M")
    public void refresh() {
        try {
            Map<String, String> c2n = new HashMap<>();
            for (Map<String, Object> row : jdbcTemplate.queryForList(ORG_SQL)) {
                String code = row.get("code") == null ? "" : String.valueOf(row.get("code"));
                String name = row.get("name") == null ? "" : String.valueOf(row.get("name"));
                if (!code.isEmpty() && !name.isEmpty()) {
                    c2n.put(code, name);
                }
            }
            Map<String, List<String>> n2c = new HashMap<>();
            c2n.forEach((code, name) -> n2c.computeIfAbsent(name, k -> new ArrayList<>()).add(code));
            codeToName.set(c2n);
            nameToCodes.set(n2c);
        } catch (Exception e) {
            log.warn("组织名称缓存刷新失败：{}", e.getMessage());
        }
    }

    /** 展示层把「组织：XC000100010002」转换为「组织：产品部」。 */
    public String display(String aclTags) {
        if (aclTags == null || aclTags.isBlank() || !aclTags.contains("XC")) {
            return aclTags;
        }
        Map<String, String> names = codeToName.get();
        Matcher m = ORG_CODE.matcher(aclTags);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String name = names.get(m.group());
            m.appendReplacement(sb, Matcher.quoteReplacement(name == null ? m.group() : name));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** 按组织显示名称反查编码，便于按名称搜索权限标签。 */
    public List<String> codesOfName(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        List<String> codes = new ArrayList<>();
        String kw = keyword.trim();
        nameToCodes.get().forEach((name, list) -> {
            if (name.contains(kw)) {
                codes.addAll(list);
            }
        });
        return codes;
    }
}
