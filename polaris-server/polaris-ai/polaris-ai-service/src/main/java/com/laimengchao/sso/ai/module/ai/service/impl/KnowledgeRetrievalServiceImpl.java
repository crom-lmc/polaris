package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ai.module.ai.entity.AiKnowledgeChunk;
import com.laimengchao.sso.ai.module.ai.mapper.AiKnowledgeChunkMapper;
import com.laimengchao.sso.ai.module.ai.service.KnowledgeRetrievalService;
import com.laimengchao.sso.ai.module.ai.support.AclSupport;
import com.laimengchao.sso.ai.module.ai.support.TextSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 轻量 RAG 检索实现：先按 ACL 硬过滤 + 关键词下推 SQL 召回候选，
 * 再在内存中按标题/正文命中打分取 Top-K；不引入向量库。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeRetrievalServiceImpl implements KnowledgeRetrievalService {

    private static final int CANDIDATE_CAP = 3000;
    /** 最低相关性分：标题命中按 3 倍计，需多词命中才进入上下文，避免单泛词误召回。 */
    private static final int MIN_SCORE = 8;
    private static final int WIKI_TITLE_CAP = 3000;
    private static final java.util.regex.Pattern NORMALIZE = java.util.regex.Pattern.compile("[\\s，。？?！!、：:「」《》\"'（）()【】\\[\\]~～·,.;:]+");
    private static final java.util.regex.Pattern YEAR = java.util.regex.Pattern.compile("(19|20)\\d{2}");
    private static final java.util.regex.Pattern MONTH = java.util.regex.Pattern.compile("(\\d{1,2})月");
    private static final java.util.regex.Pattern CJK_RUN = java.util.regex.Pattern.compile("[\\u4e00-\\u9fa5]{2,}");
    private static final java.util.regex.Pattern GENERIC_TITLE_WORD = java.util.regex.Pattern.compile(
            "月报|周报|季报|年报|报告|制度|规范|流程|方案|总结|说明|手册|公告|通知|工作|管理|部门|内容|关于|年|月|的");
    private static final Set<String> GENERIC_ONLY_TITLES = Set.of(
            "月报", "周报", "季报", "年报", "报告", "制度", "规范", "流程", "方案", "总结", "说明", "手册", "公告", "通知");

    private final AiKnowledgeChunkMapper chunkMapper;
    private final JdbcTemplate jdbcTemplate;
    private final TextSupport textSupport;
    private final AclSupport aclSupport;

    @Override
    public List<AiKnowledgeChunk> search(String question, int topK) {
        Set<String> base = textSupport.keywords(question);
        Set<String> keywords = textSupport.expandKeywords(question, base);
        if (keywords.isEmpty()) {
            return List.of();
        }
        // SQL LIKE 名额优先留给问题原文词，再补同义词，避免扩展词挤掉「年假」这类核心短词
        Comparator<String> byLength = Comparator.comparingInt(String::length).reversed();
        List<String> ordered = new ArrayList<>(base);
        ordered.sort(byLength);
        List<String> extras = keywords.stream().filter(k -> !base.contains(k)).sorted(byLength).toList();
        ordered.addAll(extras.subList(0, Math.min(12, extras.size())));
        List<String> terms = ordered.size() > 32 ? new ArrayList<>(ordered.subList(0, 32)) : ordered;
        Set<String> roots = aclSupport.currentRoots();
        LambdaQueryWrapper<AiKnowledgeChunk> w = new LambdaQueryWrapper<>();
        aclSupport.applyChunkAcl(w, roots);
        w.and(q -> {
            boolean first = true;
            for (String term : terms) {
                if (first) {
                    q.like(AiKnowledgeChunk::getTitle, term).or().like(AiKnowledgeChunk::getContent, term);
                    first = false;
                } else {
                    q.or().like(AiKnowledgeChunk::getTitle, term).or().like(AiKnowledgeChunk::getContent, term);
                }
            }
        });
        // 标题命中的切片单独召回：避免被大量更新的正文命中切片挤出候选池（标题精确匹配的文档必须可见）
        LambdaQueryWrapper<AiKnowledgeChunk> titleW = new LambdaQueryWrapper<>();
        aclSupport.applyChunkAcl(titleW, roots);
        titleW.and(q -> {
            boolean first = true;
            for (String term : terms) {
                if (first) {
                    q.like(AiKnowledgeChunk::getTitle, term);
                    first = false;
                } else {
                    q.or().like(AiKnowledgeChunk::getTitle, term);
                }
            }
        });
        titleW.orderByDesc(AiKnowledgeChunk::getUpdatedAt).last("LIMIT 1000");
        w.orderByDesc(AiKnowledgeChunk::getUpdatedAt).last("LIMIT " + CANDIDATE_CAP);
        List<AiKnowledgeChunk> candidates = new ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (AiKnowledgeChunk c : chunkMapper.selectList(titleW)) {
            if (c.getId() != null && seen.add(c.getId())) {
                candidates.add(c);
            }
        }
        for (AiKnowledgeChunk c : chunkMapper.selectList(w)) {
            if (c.getId() != null && seen.add(c.getId())) {
                candidates.add(c);
            }
        }
        List<Scored> scored = new ArrayList<>();
        for (AiKnowledgeChunk chunk : candidates) {
            // ACL 二次硬校验：召回前过滤，不把越权切片交给模型
            if (!aclSupport.visible(chunk, roots)) {
                continue;
            }
            int score = textSupport.score(keywords, chunk.getTitle(), chunk.getContent());
            if (score >= MIN_SCORE && relevant(keywords, chunk)) {
                scored.add(new Scored(chunk, score));
            }
        }
        scored.sort(Comparator.comparingInt(Scored::score).reversed());
        // 同文档切片只留得分最高的一段，把 Top-K 名额让给不同文档，避免引用列表重复同一标题
        Map<String, Integer> perDoc = new HashMap<>();
        List<AiKnowledgeChunk> out = new ArrayList<>();
        for (Scored s : scored) {
            AiKnowledgeChunk c = s.chunk();
            String doc = (c.getSourceKey() == null ? "" : c.getSourceKey()) + "|"
                    + (c.getSourceId() == null ? "" : c.getSourceId());
            if (perDoc.getOrDefault(doc, 0) >= 1) {
                continue;
            }
            perDoc.put(doc, 1);
            out.add(c);
            if (out.size() >= Math.max(1, topK)) {
                break;
            }
        }
        return out;
    }

    /** 过滤仅命中零散 2 字泛词的结果：需命中长词、标题多词或达到足够关键词覆盖率。 */
    private boolean relevant(Set<String> keywords, AiKnowledgeChunk chunk) {
        String title = chunk.getTitle() == null ? "" : chunk.getTitle().toLowerCase(Locale.ROOT);
        String content = chunk.getContent() == null ? "" : chunk.getContent().toLowerCase(Locale.ROOT);
        int hitCount = 0;
        int titleHits = 0;
        boolean longHit = false;
        for (String kw : keywords) {
            String k = kw.toLowerCase(Locale.ROOT);
            boolean inTitle = title.contains(k);
            if (inTitle || content.contains(k)) {
                hitCount++;
                if (k.length() >= 3) {
                    longHit = true;
                }
            }
            if (inTitle) {
                titleHits++;
            }
        }
        return longHit || titleHits >= 2 || (hitCount >= 3 && hitCount * 100 >= keywords.size() * 30);
    }

    @Override
    public boolean hasAnyChunks() {
        return chunkMapper.selectCount(new LambdaQueryWrapper<AiKnowledgeChunk>()) > 0;
    }

    /**
     * 问题明确指向某篇 wiki 文档（按标题精确/高重合识别）且当前账号无数据权限时返回 true。
     * 只读取标题与权限字段做判定，不取正文、不回显标题或组织编码，避免权限探测泄露信息。
     */
    @Override
    public boolean deniedWikiDocument(String question) {
        if (question == null || question.isBlank()) {
            return false;
        }
        Set<String> keywords = textSupport.keywords(question);
        List<String> terms = keywords.stream()
                .filter(k -> k.length() >= 2)
                .sorted(Comparator.comparingInt(String::length).reversed())
                .limit(16)
                .toList();
        if (terms.isEmpty()) {
            return false;
        }
        StringBuilder sql = new StringBuilder(
                "SELECT title, visibility, org_code, specified_orgs FROM polaris_wiki.wiki_article "
                        + "WHERE deleted=0 AND status='PUBLISHED' AND (");
        for (int i = 0; i < terms.size(); i++) {
            if (i > 0) {
                sql.append(" OR ");
            }
            sql.append("title LIKE ?");
        }
        sql.append(") LIMIT ").append(WIKI_TITLE_CAP);
        Object[] args = terms.stream().map(t -> "%" + t + "%").toArray();
        List<Map<String, Object>> rows;
        try {
            rows = jdbcTemplate.queryForList(sql.toString(), args);
        } catch (Exception e) {
            log.warn("wiki 无权限文档检测跳过：{}", e.getMessage());
            return false;
        }
        String q = normalize(question);
        if (q.length() < 3) {
            return false;
        }
        Set<String> qLong = longWords(keywords);
        Set<String> roots = aclSupport.currentRoots();
        boolean exactFound = false;
        for (Map<String, Object> row : rows) {
            String title = str(row, "title");
            String t = normalize(title);
            if (t.length() < 3 || GENERIC_ONLY_TITLES.contains(t)) {
                continue;
            }
            // 问题完整包含标题，或问题与标题在长度、年份/月份、字符与长词上高度一致（应对词序变化）
            boolean matched = q.contains(t) || titleStrongMatch(qLong, textSupport.keywords(title), q, t);
            if (!matched) {
                continue;
            }
            exactFound = true;
            AiKnowledgeChunk probe = new AiKnowledgeChunk();
            probe.setVisibility(str(row, "visibility"));
            probe.setAclOrgCode(str(row, "org_code"));
            probe.setSpecifiedOrgs(str(row, "specified_orgs"));
            // 只要精确指向的文档中有一篇有权访问，就走正常问答/原文直达，不误报无权限
            if (aclSupport.visible(probe, roots)) {
                return false;
            }
        }
        return exactFound;
    }

    private static boolean titleStrongMatch(Set<String> qLong, Set<String> tKeywords, String q, String t) {
        if (q.length() < 6 || t.length() < 6 || Math.abs(q.length() - t.length()) > 6) {
            return false;
        }
        // 年份与月份必须一致，防止「2026年12月月报」误匹配到「2026年11月月报」
        if (!numbersOf(q).equals(numbersOf(t))) {
            return false;
        }
        Set<Character> qc = charsOf(q);
        Set<Character> tc = charsOf(t);
        int common = 0;
        for (char c : tc) {
            if (qc.contains(c)) {
                common++;
            }
        }
        int denom = Math.max(qc.size(), tc.size());
        if (denom == 0 || common * 100 < denom * 75) {
            return false;
        }
        // 标题中的区分性汉字片段（如人名、部门名）必须全部出现在问题中，
        // 否则像「2026年11月月报」这类泛化提问会误匹配到「张三2026年11月月报」
        for (String part : distinctiveParts(t)) {
            if (!q.contains(part)) {
                return false;
            }
        }
        for (String kw : qLong) {
            if (kw.length() >= 3 && tKeywords.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> distinctiveParts(String title) {
        List<String> out = new ArrayList<>();
        java.util.regex.Matcher m = CJK_RUN.matcher(title);
        while (m.find()) {
            String piece = GENERIC_TITLE_WORD.matcher(m.group()).replaceAll(" ").trim();
            for (String part : piece.split("\\s+")) {
                if (part.length() >= 2) {
                    out.add(part);
                }
            }
        }
        return out;
    }

    private static Set<String> numbersOf(String s) {
        Set<String> out = new HashSet<>();
        java.util.regex.Matcher y = YEAR.matcher(s);
        while (y.find()) {
            out.add("Y:" + y.group());
        }
        java.util.regex.Matcher m = MONTH.matcher(s);
        while (m.find()) {
            out.add("M:" + Integer.parseInt(m.group(1)));
        }
        return out;
    }

    private static Set<Character> charsOf(String s) {
        Set<Character> out = new HashSet<>();
        for (char c : s.toCharArray()) {
            out.add(c);
        }
        return out;
    }

    private static Set<String> longWords(Set<String> keywords) {
        return keywords.stream().filter(k -> k.length() >= 3).collect(Collectors.toSet());
    }

    private static String normalize(String text) {
        return NORMALIZE.matcher(text == null ? "" : text.toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private record Scored(AiKnowledgeChunk chunk, int score) {
    }
}
