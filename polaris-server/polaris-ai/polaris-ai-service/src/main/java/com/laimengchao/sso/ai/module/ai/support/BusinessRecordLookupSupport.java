package com.laimengchao.sso.ai.module.ai.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiBusinessRecordSource;
import com.laimengchao.sso.ai.module.ai.mapper.AiBusinessRecordSourceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 业务单据检索：完全由 ai_business_record_source 配置驱动，只读查询业务库。
 * <p>
 * 数据权限在 SQL 层硬过滤（SELF / ORG / PUBLIC，空范围 fail-closed），不依赖模型自觉；
 * 命中具体单号但不在可见范围时返回 denied，由助手统一回复「您没有权限访问该单据！」，不泄露标题与字段。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BusinessRecordLookupSupport {

    private static final Pattern IDENT = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");
    private static final Pattern TABLE_NAME = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*\\.[a-zA-Z_][a-zA-Z0-9_]*$");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z_][a-zA-Z0-9_]*)(\\|lower)?\\}");
    /** 单号形态：2 位以上大写字母前缀 + 数字/连字符，如 BX-20260523-006499 / LV-2026-xxx */
    private static final Pattern DOC_NO = Pattern.compile("[A-Z]{2,}[-/]?[0-9][0-9A-Za-z-]{3,}");
    /** 第一人称主语（排除「帮我 / 给我们 / 我们」等组织范围或代查句式） */
    private static final Pattern SELF_SUBJECT = Pattern.compile("(?<![帮给为替])我(?!们)");
    private static final Set<String> FILLERS = Set.of(
            "查一下", "查询", "查查", "帮我", "我的", "记录", "单据", "数据", "详情", "请问", "最近",
            "所有", "列出", "看看", "一下", "单号", "有没有", "多少", "的", "了", "吗", "呢", "啊", "请",
            "给我", "找一下", "搜一下", "检索", "关于", "和", "与", "或", "在", "是", "有", "几张", "哪张",
            "本月", "这个月", "当月", "上月", "上个月", "今年", "本年", "内", "情况",
            "查看", "看下", "查下", "统计", "汇总", "列表", "信息", "帮我查", "台账");

    private final AiBusinessRecordSourceMapper sourceMapper;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final Map<String, TableMeta> tableMetaCache = new ConcurrentHashMap<>();

    /** 检索结果，denied=true 表示命中具体单号但无权限，禁止输出任何单据信息。 */
    public record Result(boolean denied, List<AiResponses.BusinessRecordVO> records, String sourceName) {
    }

    private record Acl(String sql, List<Object> args) {
    }

    private record TableMeta(boolean hasDeleted, boolean hasCreatedAt) {
    }

    /** 从问题解析的时间范围：month 为 YYYY-MM（仅月粒度），start/end 为左闭右开日期边界。 */
    private record DateRange(String month, String start, String end) {
    }

    public List<AiBusinessRecordSource> enabledSources() {
        return sourceMapper.selectList(new LambdaQueryWrapper<AiBusinessRecordSource>()
                .eq(AiBusinessRecordSource::getEnabled, true)
                .orderByAsc(AiBusinessRecordSource::getId));
    }

    public Optional<AiBusinessRecordSource> byTplKey(String tplKey) {
        if (tplKey == null || tplKey.isBlank()) return Optional.empty();
        return enabledSources().stream().filter(s -> tplKey.equals(s.getTplKey())).findFirst();
    }

    /**
     * 识别并检索业务单据。返回 Optional.empty() 表示这个问题不是单据检索，应继续走问答/填单流程。
     */
    public Optional<Result> search(String question, String accountId, String username, Set<String> orgRoots) {
        if (question == null || question.isBlank()) return Optional.empty();
        List<AiBusinessRecordSource> sources = enabledSources();
        if (sources.isEmpty()) return Optional.empty();

        Matcher noMatcher = DOC_NO.matcher(question);
        String explicitNo = noMatcher.find() ? noMatcher.group() : "";
        String displayName = currentDisplayName(accountId, username);

        // 1) 明确给出单号：先定位所属配置源，再按 ACL 复核；命中但不可见直接拒绝，不泄露信息
        if (!explicitNo.isEmpty()) {
            for (AiBusinessRecordSource src : sources) {
                if (!safeIdent(src.getNoField()) || !safeTable(src.getTableName())) continue;
                String sql = "SELECT `" + src.getNoField() + "` FROM " + src.getTableName()
                        + " WHERE `" + src.getNoField() + "` = ?" + softDelete(src.getTableName()) + " LIMIT 1";
                List<Map<String, Object>> exists = jdbcTemplate.queryForList(sql, explicitNo);
                if (!exists.isEmpty()) {
                    List<AiResponses.BusinessRecordVO> visible = queryRecords(src, explicitNo,
                            List.of(), accountId, username, displayName, orgRoots);
                    if (visible.isEmpty()) {
                        return Optional.of(new Result(true, List.of(), src.getName()));
                    }
                    return Optional.of(new Result(false, visible, src.getName()));
                }
            }
        }

        // 2) 关键词打分识别业务类型：最长命中词优先，避免「考勤」被排在前面的「补卡单」等词抢走
        String q = question.toLowerCase(Locale.ROOT);
        AiBusinessRecordSource matched = null;
        int bestScore = 0;
        for (AiBusinessRecordSource src : sources) {
            int score = 0;
            for (String kw : split(src.getKeywords())) {
                if (kw.length() >= 2 && q.contains(kw.toLowerCase(Locale.ROOT))) {
                    score = Math.max(score, kw.length() * 10 + 1);
                }
            }
            if (score > bestScore) {
                bestScore = score;
                matched = src;
            }
        }
        if (matched == null) return Optional.empty();

        List<String> terms = extractTerms(question, matched);
        boolean mineOnly = question.contains("我的") || question.contains("我提交")
                || question.contains("我申请") || question.contains("本人")
                || SELF_SUBJECT.matcher(question).find();
        List<AiResponses.BusinessRecordVO> rows = queryRecords(matched, "", terms,
                accountId, username, displayName, orgRoots, mineOnly,
                parseDateRange(question));
        return Optional.of(new Result(false, rows, matched.getName()));
    }

    private List<AiResponses.BusinessRecordVO> queryRecords(AiBusinessRecordSource src, String exactNo,
                                                            List<String> terms, String accountId, String username,
                                                            String displayName, Set<String> orgRoots) {
        return queryRecords(src, exactNo, terms, accountId, username, displayName, orgRoots, false, null);
    }

    private List<AiResponses.BusinessRecordVO> queryRecords(AiBusinessRecordSource src, String exactNo,
                                                            List<String> terms, String accountId, String username,
                                                            String displayName, Set<String> orgRoots, boolean mineOnly,
                                                            DateRange range) {
        if (!safeTable(src.getTableName())) return List.of();
        Acl acl = aclClause(src, accountId, username, displayName, orgRoots);
        if (acl == null) return List.of(); // fail-closed

        StringBuilder sql = new StringBuilder("SELECT * FROM ").append(src.getTableName())
                .append(" WHERE 1 = 1").append(softDelete(src.getTableName()));
        List<Object> args = new ArrayList<>();

        if (exactNo != null && !exactNo.isEmpty()) {
            sql.append(" AND `").append(src.getNoField()).append("` = ?");
            args.add(exactNo);
        } else if (!terms.isEmpty()) {
            Set<String> fields = new LinkedHashSet<>();
            if (safeIdent(src.getNoField())) fields.add(src.getNoField());
            for (String f : split(src.getSearchFields())) {
                if (safeIdent(f)) fields.add(f);
            }
            if (!fields.isEmpty()) {
                sql.append(" AND (");
                boolean first = true;
                for (String term : terms) {
                    for (String f : fields) {
                        if (!first) sql.append(" OR ");
                        first = false;
                        sql.append("`").append(f).append("` LIKE ?");
                        args.add("%" + term + "%");
                    }
                }
                sql.append(")");
            }
        }
        sql.append(acl.sql());
        args.addAll(acl.args());
        // 「我的 XX」在可见组织范围内进一步限定本人归属；无归属列时 fail-closed，不返回他人数据
        if (mineOnly && !"PUBLIC".equals(upper(src.getAclMode(), "SELF"))) {
            List<Object> mineVals = ownerValues(src, accountId, username, displayName);
            if (mineVals.isEmpty() || !safeIdent(src.getOwnerField())) return List.of();
            sql.append(" AND ").append(ownerCondition("`" + src.getOwnerField() + "`", mineVals.size()));
            args.addAll(mineVals);
        }
        appendDateClause(sql, args, src, range);
        int limit = src.getLimitSize() == null ? 8 : Math.max(1, Math.min(src.getLimitSize(), 20));
        sql.append(" ORDER BY ").append(orderColumn(src)).append(" DESC LIMIT ").append(limit);

        log.info("业务单据检索：tpl={} sql={} args={}", src.getTplKey(), sql, args);
        List<Map<String, Object>> rows;
        try {
            rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        } catch (Exception e) {
            log.warn("业务单据检索失败：source={} err={}", src.getTplKey(), e.getMessage());
            return List.of();
        }
        JsonNode labels = valueLabels(src.getValueLabels());
        List<AiResponses.BusinessRecordVO> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            out.add(toVO(src, row, labels));
        }
        return out;
    }

    /** 数据权限硬过滤：空范围 fail-closed，返回 null 表示拒绝查询。 */
    private Acl aclClause(AiBusinessRecordSource src, String accountId, String username,
                          String displayName, Set<String> orgRoots) {
        String mode = upper(src.getAclMode(), "SELF");
        String ownerCol = safeIdent(src.getOwnerField()) ? "`" + src.getOwnerField() + "`" : "";
        String orgCol = safeIdent(src.getOrgField()) ? "`" + src.getOrgField() + "`" : "";
        List<Object> ownerVals = ownerValues(src, accountId, username, displayName);

        if ("PUBLIC".equals(mode)) {
            return new Acl("", List.of());
        }
        if ("ORG".equals(mode) && !orgCol.isEmpty() && orgRoots != null && !orgRoots.isEmpty()) {
            StringBuilder sb = new StringBuilder(" AND (");
            List<Object> args = new ArrayList<>();
            boolean first = true;
            for (String root : orgRoots) {
                if (root == null || root.isBlank()) continue;
                if (!first) sb.append(" OR ");
                first = false;
                sb.append(orgCol).append(" LIKE ?");
                args.add(root + "%");
            }
            if (first) return null; // 空组织范围 fail-closed
            if (!ownerCol.isEmpty() && !ownerVals.isEmpty()) {
                sb.append(" OR ").append(ownerCondition(ownerCol, ownerVals.size()));
                args.addAll(ownerVals);
            } else {
                sb.append(" OR 1 = 0");
            }
            return new Acl(sb.append(")").toString(), args);
        }
        // SELF 或 ORG 但无组织范围：仅本人
        if (ownerCol.isEmpty() || ownerVals.isEmpty()) return null;
        return new Acl(" AND " + ownerCondition(ownerCol, ownerVals.size()), ownerVals);
    }

    private List<Object> ownerValues(AiBusinessRecordSource src, String accountId,
                                     String username, String displayName) {
        String ownerMode = upper(src.getOwnerMode(), "ACCOUNT");
        List<Object> vals = new ArrayList<>();
        if (!safeIdent(src.getOwnerField())) return vals;
        if ("EMPLOYEE_ID".equals(ownerMode)) {
            // 业务表按 ehr_employee.id 归属时，先由登录账号解析员工 ID，再在 SQL 层硬过滤
            if (accountId == null || accountId.isBlank()) return vals;
            try {
                for (Map<String, Object> row : jdbcTemplate.queryForList(
                        "SELECT id FROM ehr.ehr_employee WHERE deleted = 0 AND account_id = ?",
                        Long.parseLong(accountId))) {
                    Object empId = row.get("id");
                    if (empId != null && !vals.contains(empId)) vals.add(empId);
                }
            } catch (Exception ignored) {
                // 员工档案不可用时返回空集，由 aclClause fail-closed
            }
            return vals;
        }
        if (!"NAME".equals(ownerMode)) {
            addIf(vals, accountId);
            addIf(vals, username);
        }
        if (!"ACCOUNT".equals(ownerMode)) {
            addIf(vals, displayName);
        }
        return vals;
    }

    private String ownerCondition(String ownerCol, int count) {
        StringBuilder sb = new StringBuilder(ownerCol).append(" IN (");
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(", ");
            sb.append('?');
        }
        return sb.append(')').toString();
    }

    /** 时间过滤仅在问题中出现时间词时生效，避免误伤「全部记录」类问答。
     *  未显式配置业务日期列时，用表自带 created_at 兜底，避免时间词被静默忽略。 */
    private void appendDateClause(StringBuilder sql, List<Object> args,
                                  AiBusinessRecordSource src, DateRange range) {
        if (range == null) return;
        String field = src.getDateField();
        String scope = upper(src.getDateScope(), "");
        if (!safeIdent(field) || scope.isEmpty()) {
            if (!meta(src.getTableName()).hasCreatedAt()) return;
            field = "created_at";
            scope = "RANGE";
        }
        String col = "`" + field + "`";
        if ("MONTH".equals(scope) && range.month() != null) {
            if ("month".equalsIgnoreCase(field)) {
                sql.append(" AND ").append(col).append(" = ?");
                args.add(range.month());
            } else {
                sql.append(" AND ").append(col).append(" >= ? AND ").append(col).append(" < ?");
                args.add(range.start());
                args.add(range.end());
            }
        } else if ("RANGE".equals(scope) && range.start() != null) {
            sql.append(" AND ").append(col).append(" >= ?");
            args.add(range.start());
            if (range.end() != null) {
                sql.append(" AND ").append(col).append(" < ?");
                args.add(range.end());
            }
        }
    }

    private static DateRange parseDateRange(String question) {
        if (question == null || question.isBlank()) return null;
        LocalDate today = LocalDate.now();
        Matcher ym = Pattern.compile("(20\\d{2})\\s*[-/年]\\s*(\\d{1,2})\\s*月?").matcher(question);
        if (ym.find()) {
            int y = Integer.parseInt(ym.group(1));
            int m = Integer.parseInt(ym.group(2));
            if (m >= 1 && m <= 12) {
                YearMonth month = YearMonth.of(y, m);
                return new DateRange(month.toString(), month.atDay(1).toString(), month.plusMonths(1).atDay(1).toString());
            }
        }
        if (question.contains("本月") || question.contains("这个月") || question.contains("当月")) {
            YearMonth month = YearMonth.from(today);
            return new DateRange(month.toString(), month.atDay(1).toString(), month.plusMonths(1).atDay(1).toString());
        }
        if (question.contains("上月") || question.contains("上个月")) {
            YearMonth month = YearMonth.from(today).minusMonths(1);
            return new DateRange(month.toString(), month.atDay(1).toString(), month.plusMonths(1).atDay(1).toString());
        }
        if (question.contains("今年") || question.contains("本年")) {
            return new DateRange(null, today.withDayOfYear(1).toString(), today.plusYears(1).withDayOfYear(1).toString());
        }
        Matcher days = Pattern.compile("(?:近|最近)\\s*(\\d{1,3})\\s*天").matcher(question);
        if (days.find()) {
            int n = Math.max(1, Math.min(366, Integer.parseInt(days.group(1))));
            return new DateRange(null, today.minusDays(n).toString(), today.plusDays(1).toString());
        }
        return null;
    }

    private AiResponses.BusinessRecordVO toVO(AiBusinessRecordSource src, Map<String, Object> row, JsonNode labels) {
        List<AiResponses.LabelValue> fields = new ArrayList<>();
        String title = "";
        String no = src.getNoField() == null ? "" : str(row.get(src.getNoField()));
        for (String spec : split(src.getDisplayFields())) {
            String col = spec;
            String label = spec;
            int colon = spec.indexOf(':');
            if (colon > 0) {
                col = spec.substring(0, colon).trim();
                label = spec.substring(colon + 1).trim();
            }
            if (!safeIdent(col)) continue;
            String raw = str(row.get(col));
            String shown = translate(labels, col, raw);
            fields.add(AiResponses.LabelValue.builder().label(label).value(shown).build());
            if (title.isEmpty() && !shown.isEmpty()) title = shown;
        }
        if (title.isEmpty()) title = no;
        return AiResponses.BusinessRecordVO.builder()
                .id(str(row.get("id")))
                .tplKey(src.getTplKey())
                .sourceName(src.getName())
                .title(title)
                .no(no)
                .fields(fields)
                .detailUrl(renderUrl(src.getDetailUrl(), row))
                .build();
    }

    private String renderUrl(String template, Map<String, Object> row) {
        if (template == null || template.isBlank()) return "";
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String val = str(row.get(m.group(1)));
            if (m.group(2) != null) {
                val = val.toLowerCase(Locale.ROOT);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(URLEncoder.encode(val, StandardCharsets.UTF_8)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String translate(JsonNode labels, String col, String raw) {
        if (labels == null || raw.isEmpty()) return raw;
        JsonNode colNode = labels.get(col);
        if (colNode == null || !colNode.isObject()) return raw;
        JsonNode mapped = colNode.get(raw);
        return mapped == null || mapped.isNull() ? raw : mapped.asText();
    }

    private JsonNode valueLabels(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            log.warn("单据展示值翻译配置格式错误：{}", e.getMessage());
            return null;
        }
    }

    private String currentDisplayName(String accountId, String username) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT name FROM ehr.ehr_employee WHERE deleted = 0 AND account_id = ? LIMIT 1",
                    accountId == null ? -1L : Long.parseLong(accountId));
            if (!rows.isEmpty()) return str(rows.get(0).get("name"));
        } catch (Exception ignored) {
            // 员工表不可用时按登录名兜底
        }
        return username == null ? "" : username;
    }

    private static List<String> extractTerms(String question, AiBusinessRecordSource src) {
        String s = question.trim();
        // 长词优先剥离触发词，避免「合同」先剥离破坏「合同台账」等长词
        List<String> kws = new ArrayList<>(split(src.getKeywords()));
        kws.sort((a, b) -> Integer.compare(b.length(), a.length()));
        for (String kw : kws) {
            s = s.replace(kw, " ");
        }
        if (src.getName() != null && !src.getName().isBlank()) {
            s = s.replace(src.getName(), " ");
        }
        for (String f : FILLERS) {
            s = s.replace(f, " ");
        }
        List<String> out = new ArrayList<>();
        for (String part : s.split("[\\s,，。？?！!、:：/]+")) {
            String p = part.trim();
            if (p.length() >= 2 && p.length() <= 32 && !DOC_NO.matcher(p).matches()) {
                out.add(p);
            }
            if (out.size() >= 3) break;
        }
        return out;
    }

    private String softDelete(String table) {
        return meta(table).hasDeleted() ? " AND deleted = 0" : "";
    }

    private String orderColumn(AiBusinessRecordSource src) {
        return meta(src.getTableName()).hasCreatedAt() ? "`created_at`" : "`id`";
    }

    private TableMeta meta(String table) {
        return tableMetaCache.computeIfAbsent(table, t -> {
            try {
                List<Map<String, Object>> cols = jdbcTemplate.queryForList(
                        "SELECT column_name FROM information_schema.columns WHERE table_schema = ? AND table_name = ?",
                        t.substring(0, t.indexOf('.')), t.substring(t.indexOf('.') + 1));
                boolean deleted = false;
                boolean created = false;
                for (Map<String, Object> c : cols) {
                    String name = str(c.get("COLUMN_NAME"));
                    if ("deleted".equalsIgnoreCase(name)) deleted = true;
                    if ("created_at".equalsIgnoreCase(name)) created = true;
                }
                return new TableMeta(deleted, created);
            } catch (Exception e) {
                log.warn("读取业务表元数据失败：{} {}", t, e.getMessage());
                return new TableMeta(true, false);
            }
        });
    }

    private static void addIf(List<Object> list, String v) {
        if (v != null && !v.isBlank() && !list.contains(v)) list.add(v);
    }

    private static String upper(String s, String def) {
        return s == null || s.isBlank() ? def : s.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean safeIdent(String s) {
        return s != null && IDENT.matcher(s).matches();
    }

    private static boolean safeTable(String s) {
        return s != null && TABLE_NAME.matcher(s).matches();
    }

    private static List<String> split(String s) {
        if (s == null || s.isBlank()) return List.of();
        List<String> out = new ArrayList<>();
        for (String part : s.split("[,，]")) {
            String p = part.trim();
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
