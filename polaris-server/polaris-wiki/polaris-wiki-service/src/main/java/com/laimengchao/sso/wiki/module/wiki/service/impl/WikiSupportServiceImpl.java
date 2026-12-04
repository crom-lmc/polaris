package com.laimengchao.sso.wiki.module.wiki.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.laimengchao.sso.ehr.client.api.EhrOrgApi;
import com.laimengchao.sso.ehr.client.dto.R;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticle;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiArticleMapper;
import com.laimengchao.sso.wiki.module.wiki.service.WikiSupportService;
import com.laimengchao.sso.wiki.module.wiki.support.WikiAttachments;
import com.laimengchao.sso.wiki.module.wiki.support.WikiVisibilityScope;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import com.laimengchao.sso.wiki.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 平台代理与统计：所有报表先按可见范围过滤明细再聚合。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WikiSupportServiceImpl implements WikiSupportService {

    private static final String STATUS_PUBLISHED = "PUBLISHED";
    /** 组织树是全局只读主数据：成功缓存 10 分钟，失败只缓存 15 秒避免前端重试被长时间挡住。 */
    private static final long ORG_TREE_TTL_MS = 10L * 60 * 1000;
    private static final long ORG_TREE_FAILURE_TTL_MS = 15L * 1000;

    private volatile List<Map<String, Object>> orgTreeCache = List.of();
    private volatile long orgTreeCacheExpiresAt = 0L;

    private final EhrOrgApi ehrOrgApi;
    private final WikiArticleMapper articleMapper;
    private final WikiAttachments attachments;
    private final DataScopeService dataScopeService;

    @Override
    public List<Map<String, Object>> orgTree() {
        if (System.currentTimeMillis() < orgTreeCacheExpiresAt) {
            return orgTreeCache;
        }
        synchronized (this) {
            if (System.currentTimeMillis() < orgTreeCacheExpiresAt) {
                return orgTreeCache;
            }
            List<Map<String, Object>> data = List.of();
            try {
                R<List<Map<String, Object>>> resp = ehrOrgApi.tree();
                if (resp != null && resp.ok() && resp.getData() != null) {
                    data = List.copyOf(resp.getData());
                }
            } catch (Exception e) {
                log.warn("获取 EHR 组织树失败：{}", e.getMessage());
            }
            orgTreeCache = data;
            orgTreeCacheExpiresAt = System.currentTimeMillis()
                    + (data.isEmpty() ? ORG_TREE_FAILURE_TTL_MS : ORG_TREE_TTL_MS);
            return orgTreeCache;
        }
    }

    /**
     * 申请人默认部门由服务端按 AccountContext → EHR 在职员工 → 组织树反查，
     * 前端 /api/auth/me 的雪花 ID 只作展示，不参与匹配（避免精度丢失）。
     */
    @Override
    public WikiVOs.ProfileVO myProfile() {
        WikiVOs.ProfileVO vo = new WikiVOs.ProfileVO();
        Long accountId = AccountContext.getAccountId();
        vo.setAccountId(accountId == null ? "" : String.valueOf(accountId));
        vo.setUsername(nvl(AccountContext.getUsername()));
        String scope = dataScopeService.currentScopeCode();
        vo.setScopeCode(nvl(scope));
        vo.setOrgCode(scope == null || scope.isBlank() ? "" : scope.split(",")[0].trim());
        if (accountId == null) {
            log.warn("知识库默认部门解析失败：当前账号上下文为空");
            return vo;
        }
        String account = String.valueOf(accountId);
        Map<String, Object> emp = activeEmployees().stream()
                .filter(e -> account.equals(text(e.get("id"))))
                .findFirst().orElse(null);
        if (emp == null) {
            log.warn("知识库默认部门解析失败：EHR 未找到账号 {} 对应的在职员工", account);
            return vo;
        }
        vo.setDisplayName(text(emp.get("name")));
        String orgId = text(emp.get("orgId"));
        if (orgId.isBlank()) {
            log.warn("知识库默认部门解析失败：账号 {} 对应员工未维护所属组织", account);
            return vo;
        }
        Map<String, Object> org = orgTree().stream()
                .filter(n -> orgId.equals(text(n.get("id"))))
                .findFirst().orElse(null);
        if (org == null) {
            log.warn("知识库默认部门解析失败：EHR 组织 {} 不存在", orgId);
            return vo;
        }
        vo.setDeptName(text(org.get("name")));
        String code = text(org.get("code"));
        if (!code.isBlank()) {
            vo.setOrgCode(code);
        }
        return vo;
    }

    private List<Map<String, Object>> activeEmployees() {
        try {
            R<List<Map<String, Object>>> resp = ehrOrgApi.activeEmployees();
            return resp != null && resp.ok() && resp.getData() != null ? resp.getData() : List.of();
        } catch (Exception e) {
            log.warn("知识库默认申请人读取 EHR 在职员工失败：{}", e.getMessage());
            return List.of();
        }
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String nvl(String value) {
        return value == null ? "" : value;
    }

    @Override
    public String upload(WikiRequests.UploadBodyRequest body) {
        return attachments.upload(body);
    }

    @Override
    public List<WikiVOs.StatCardVO> overviewStats() {
        return buildStats(visibleArticles());
    }

    @Override
    public WikiVOs.DashboardVO dashboardStats() {
        List<WikiArticle> rows = visibleArticles();
        WikiVOs.DashboardVO vo = new WikiVOs.DashboardVO();
        vo.setStats(buildStats(rows));
        vo.setTrend(buildTrend(rows));
        vo.setCategories(buildCategories(rows));
        vo.setSpaces(buildSpaces(rows));
        vo.setContributors(buildContributors(rows));
        return vo;
    }

    private List<WikiVOs.StatCardVO> buildStats(List<WikiArticle> rows) {
        List<WikiVOs.StatCardVO> out = new ArrayList<>();
        out.add(card("知识总数", rows.size(), "当前可见范围"));
        long views = rows.stream().mapToLong(r -> r.getViewCount() == null ? 0 : r.getViewCount()).sum();
        out.add(card("累计浏览", views, "先过滤再聚合"));
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        long published = rows.stream().filter(r -> r.getCreatedAt() != null && !r.getCreatedAt().isBefore(monthStart))
                .count();
        out.add(card("本月新增", published, "按创建时间"));
        long contributors = rows.stream().map(WikiArticle::getAuthorName).filter(n -> n != null && !n.isBlank())
                .distinct().count();
        out.add(card("贡献人数", contributors, "本月活跃"));
        return out;
    }

    @Override
    public List<Map<String, Object>> trend() {
        return buildTrend(visibleArticles());
    }

    private List<Map<String, Object>> buildTrend(List<WikiArticle> rows) {
        Map<String, long[]> buckets = new LinkedHashMap<>();
        LocalDate now = LocalDate.now();
        for (int i = 5; i >= 0; i--) {
            String key = now.minusMonths(i).toString().substring(0, 7);
            buckets.put(key, new long[2]);
        }
        for (WikiArticle r : rows) {
            if (r.getCreatedAt() == null) {
                continue;
            }
            String key = r.getCreatedAt().toString().substring(0, 7);
            long[] bucket = buckets.get(key);
            if (bucket != null) {
                bucket[0]++;
                bucket[1] += r.getViewCount() == null ? 0 : r.getViewCount();
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, long[]> e : buckets.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", e.getKey());
            row.put("published", e.getValue()[0]);
            row.put("views", e.getValue()[1]);
            out.add(row);
        }
        return out;
    }

    @Override
    public List<Map<String, Object>> categoryStats() {
        return buildCategories(visibleArticles());
    }

    private List<Map<String, Object>> buildCategories(List<WikiArticle> rows) {
        Map<String, List<WikiArticle>> grouped = rows.stream()
                .collect(Collectors.groupingBy(r -> r.getCategory() == null || r.getCategory().isBlank()
                        ? "未分类" : r.getCategory()));
        return grouped.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, List<WikiArticle>> e) -> e.getValue().size()).reversed())
                .map(e -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("category", e.getKey());
                    row.put("count", e.getValue().size());
                    return row;
                }).collect(Collectors.toList());
    }

    @Override
    public Map<String, Long> orgArticleCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        // 角标只需要组织编码和计数，直接在 SQL 里分组，不把整批知识拉进内存。
        QueryWrapper<WikiArticle> q = new QueryWrapper<WikiArticle>()
                .select("org_code, COUNT(*) AS cnt")
                .eq("status", STATUS_PUBLISHED)
                .isNotNull("org_code")
                .ne("org_code", "");
        // 组织树角标只服务「授权知识」页签，必须与列表 applyScoped 同口径：ORG / SPECIFIED，不含 PUBLIC。
        WikiVisibilityScope.applyScoped(q, WikiVisibilityScope.roots(dataScopeService.currentScopeCode()));
        q.groupBy("org_code");
        for (Map<String, Object> row : articleMapper.selectMaps(q)) {
            String code = text(row.get("org_code"));
            Object cnt = row.get("cnt");
            if (!code.isBlank() && cnt instanceof Number) {
                counts.put(code, ((Number) cnt).longValue());
            }
        }
        return counts;
    }

    @Override
    public List<Map<String, Object>> spaceStats() {
        return buildSpaces(visibleArticles());
    }

    private List<Map<String, Object>> buildSpaces(List<WikiArticle> rows) {
        Map<String, String> orgNames = orgNames();
        Map<String, List<WikiArticle>> grouped = rows.stream()
                .filter(r -> r.getOrgCode() != null && !r.getOrgCode().isBlank())
                .collect(Collectors.groupingBy(WikiArticle::getOrgCode));
        return grouped.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, List<WikiArticle>> e) -> e.getValue().size()).reversed())
                .map(e -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    String storedSpace = text(e.getValue().get(0).getSpaceName());
                    String spaceName = orgNames.get(storedSpace);
                    if (spaceName == null || spaceName.isBlank()) {
                        spaceName = storedSpace.isBlank()
                                ? orgNames.getOrDefault(e.getKey(), e.getKey()) : storedSpace;
                    }
                    row.put("spaceName", spaceName);
                    row.put("orgCode", e.getKey());
                    row.put("orgName", orgNames.getOrDefault(e.getKey(), e.getKey()));
                    row.put("count", e.getValue().size());
                    row.put("views", e.getValue().stream()
                            .mapToLong(r -> r.getViewCount() == null ? 0 : r.getViewCount()).sum());
                    return row;
                }).collect(Collectors.toList());
    }

    /** 组织编码 → 组织名称，一次取回避免列表逐条远程调用；查不到时回退显示编码。 */
    private Map<String, String> orgNames() {
        Map<String, String> names = new LinkedHashMap<>();
        for (Map<String, Object> node : orgTree()) {
            String code = text(node.get("code"));
            String name = text(node.get("name"));
            if (!code.isBlank() && !name.isBlank()) {
                names.putIfAbsent(code, name);
            }
        }
        return names;
    }

    @Override
    public List<Map<String, Object>> contributors() {
        return buildContributors(visibleArticles());
    }

    private List<Map<String, Object>> buildContributors(List<WikiArticle> rows) {
        Map<String, List<WikiArticle>> grouped = rows.stream()
                .filter(r -> r.getAuthorName() != null && !r.getAuthorName().isBlank())
                .collect(Collectors.groupingBy(WikiArticle::getAuthorName));
        return grouped.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, List<WikiArticle>> e) -> e.getValue().size()).reversed())
                .limit(10)
                .map(e -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("name", e.getKey());
                    row.put("dept", e.getValue().get(0).getOwnerDept() == null ? "" : e.getValue().get(0).getOwnerDept());
                    row.put("contributions", e.getValue().size());
                    return row;
                }).collect(Collectors.toList());
    }

    private List<WikiArticle> visibleArticles() {
        // 统计只用到下列列；不查 content 等大字段，可见范围过滤下推到 SQL，避免全表载入后逐行判断。
        LambdaQueryWrapper<WikiArticle> q = new LambdaQueryWrapper<WikiArticle>()
                .select(WikiArticle::getId, WikiArticle::getVisibility, WikiArticle::getOrgCode,
                        WikiArticle::getStatus, WikiArticle::getViewCount, WikiArticle::getCreatedAt,
                        WikiArticle::getCategory, WikiArticle::getAuthorName, WikiArticle::getOwnerDept,
                        WikiArticle::getSpaceName);
        WikiVisibilityScope.applyVisible(q, WikiVisibilityScope.roots(dataScopeService.currentScopeCode()));
        return articleMapper.selectList(q);
    }

    private static WikiVOs.StatCardVO card(String label, long value, String foot) {
        WikiVOs.StatCardVO vo = new WikiVOs.StatCardVO();
        vo.setLabel(label);
        vo.setValue(value);
        vo.setFoot(foot);
        return vo;
    }
}
