package com.laimengchao.sso.wiki.module.wiki.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.wiki.common.BizNoService;
import com.laimengchao.sso.wiki.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticle;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiTopic;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiTopicArticle;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiArticleMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiTopicArticleMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiTopicMapper;
import com.laimengchao.sso.wiki.module.wiki.service.WikiTopicService;
import com.laimengchao.sso.wiki.module.wiki.service.WikiSupportService;
import com.laimengchao.sso.wiki.module.wiki.support.WikiAuditSupport;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import com.laimengchao.sso.wiki.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 专题维护：维护人即创建人；专题本身按数据权限可见，文章展示再过滤一次。 */
@Service
@RequiredArgsConstructor
public class WikiTopicServiceImpl implements WikiTopicService {

    private static final String VIS_PUBLIC = "PUBLIC";
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final WikiTopicMapper topicMapper;
    private final WikiTopicArticleMapper topicArticleMapper;
    private final WikiArticleMapper articleMapper;
    private final BizNoService bizNoService;
    private final DataScopeService dataScopeService;
    private final WikiSupportService supportService;
    private final WikiAuditSupport auditSupport;

    @Override
    public List<WikiVOs.TopicVO> list(String keyword, String maintainer) {
        LambdaQueryWrapper<WikiTopic> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(WikiTopic::getName, kw)
                    .or().like(WikiTopic::getDescription, kw)
                    .or().like(WikiTopic::getOwnerName, kw));
        }
        if (maintainer != null && !maintainer.isBlank()) {
            w.like(WikiTopic::getOwnerName, maintainer.trim());
        }
        w.orderByDesc(WikiTopic::getUpdatedAt);
        Map<String, String> orgNames = orgNames();
        return topicMapper.selectList(w).stream()
                .map(row -> toVO(row, orgNames)).collect(Collectors.toList());
    }

    @Override
    public WikiVOs.TopicVO detail(Long id) {
        WikiTopic topic = require(id);
        assertVisible(topic);
        WikiVOs.TopicVO vo = toVO(topic, orgNames());
        vo.setArticles(visibleArticlesOf(id));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WikiVOs.TopicVO create(WikiRequests.TopicSaveRequest req) {
        validate(req);
        WikiTopic row = new WikiTopic();
        row.setNo(bizNoService.next(BizNoServiceImpl.TABLE_TOPIC));
        row.setName(req.getName().trim());
        row.setDescription(req.getDescription() == null ? "" : req.getDescription().trim());
        row.setOwnerName(nvl(AccountContext.getUsername()));
        row.setOrgCode(nvl(dataScopeService.currentScopeCode()).split(",")[0].trim());
        row.setArticleCount(0);
        topicMapper.insert(row);
        saveArticles(row.getId(), req.getArticleIds());
        auditSupport.report("TOPIC_CREATE", "WIKI_TOPIC", String.valueOf(row.getId()), row.getName());
        return detail(row.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, WikiRequests.TopicSaveRequest req) {
        WikiTopic row = require(id);
        validate(req);
        row.setName(req.getName().trim());
        row.setDescription(req.getDescription() == null ? "" : req.getDescription().trim());
        topicMapper.updateById(row);
        saveArticles(id, req.getArticleIds());
        auditSupport.report("TOPIC_UPDATE", "WIKI_TOPIC", String.valueOf(id), row.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        require(id);
        topicMapper.deleteById(id);
        topicArticleMapper.delete(new LambdaQueryWrapper<WikiTopicArticle>()
                .eq(WikiTopicArticle::getTopicId, id));
        auditSupport.report("TOPIC_DELETE", "WIKI_TOPIC", String.valueOf(id), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveArticles(Long id, List<String> articleIds) {
        WikiTopic topic = require(id);
        assertVisible(topic);
        // 整组覆盖：先删旧关联，再按传入顺序重建（order 即 sort）
        topicArticleMapper.delete(new LambdaQueryWrapper<WikiTopicArticle>()
                .eq(WikiTopicArticle::getTopicId, id));
        int sort = 0;
        for (String aid : articleIds == null ? List.<String>of() : articleIds) {
            Long articleId = parseId(aid);
            if (articleId == null) continue;
            WikiArticle article = articleMapper.selectById(articleId);
            if (article == null || !STATUS_PUBLISHED.equals(article.getStatus())) continue;
            assertArticleVisible(article);
            WikiTopicArticle rel = new WikiTopicArticle();
            rel.setTopicId(id);
            rel.setArticleId(articleId);
            rel.setSort(sort++);
            rel.setOrgCode(nvl(article.getOrgCode()));
            topicArticleMapper.insert(rel);
        }
        topic.setArticleCount(topicArticleMapper.selectCount(new LambdaQueryWrapper<WikiTopicArticle>()
                .eq(WikiTopicArticle::getTopicId, id)).intValue());
        topicMapper.updateById(topic);
    }

    @Override
    public List<WikiVOs.TopicArticleVO> articleOptions() {
        return articleMapper.selectList(new LambdaQueryWrapper<WikiArticle>()
                        .eq(WikiArticle::getStatus, STATUS_PUBLISHED))
                .stream()
                .filter(this::articleVisible)
                .map(a -> {
                    WikiVOs.TopicArticleVO vo = new WikiVOs.TopicArticleVO();
                    vo.setId(String.valueOf(a.getId()));
                    vo.setNo(a.getNo());
                    vo.setTitle(a.getTitle());
                    vo.setCategory(a.getCategory());
                    return vo;
                })
                .sorted(Comparator.comparing(WikiVOs.TopicArticleVO::getTitle,
                        Comparator.nullsLast(String::compareTo)))
                .collect(Collectors.toList());
    }

    private List<WikiVOs.TopicArticleVO> visibleArticlesOf(Long topicId) {
        List<WikiTopicArticle> rels = topicArticleMapper.selectList(new LambdaQueryWrapper<WikiTopicArticle>()
                .eq(WikiTopicArticle::getTopicId, topicId)
                .orderByAsc(WikiTopicArticle::getSort));
        if (rels.isEmpty()) return new ArrayList<>();
        Map<Long, WikiArticle> articles = new LinkedHashMap<>();
        for (WikiArticle a : articleMapper.selectBatchIds(rels.stream()
                .map(WikiTopicArticle::getArticleId).collect(Collectors.toList()))) {
            articles.put(a.getId(), a);
        }
        List<WikiVOs.TopicArticleVO> out = new ArrayList<>();
        for (WikiTopicArticle rel : rels) {
            WikiArticle a = articles.get(rel.getArticleId());
            if (a == null || !articleVisible(a)) continue;
            WikiVOs.TopicArticleVO vo = new WikiVOs.TopicArticleVO();
            vo.setId(String.valueOf(a.getId()));
            vo.setNo(a.getNo());
            vo.setTitle(a.getTitle());
            vo.setCategory(a.getCategory());
            vo.setSort(rel.getSort());
            out.add(vo);
        }
        return out;
    }

    private boolean articleVisible(WikiArticle a) {
        return VIS_PUBLIC.equals(a.getVisibility()) || dataScopeService.canAccessOrg(a.getOrgCode());
    }

    private void assertArticleVisible(WikiArticle a) {
        if (!articleVisible(a)) {
            throw new BizException(ErrorCode.FORBIDDEN, "知识「" + a.getTitle() + "」不在当前数据范围内");
        }
    }

    private void assertVisible(WikiTopic topic) {
        String org = nvl(topic.getOrgCode());
        if (!org.isBlank()) dataScopeService.assertCanAccessOrg(org);
    }

    private WikiTopic require(Long id) {
        WikiTopic row = id == null ? null : topicMapper.selectById(id);
        if (row == null) throw new BizException(WikiErrorCode.TOPIC_NOT_FOUND);
        return row;
    }

    private void validate(WikiRequests.TopicSaveRequest req) {
        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "专题名称不能为空");
        }
    }

    /** 组织编码 → 组织名称，一次取回避免列表逐条远程调用；查不到时回退显示编码。 */
    private Map<String, String> orgNames() {
        Map<String, String> names = new HashMap<>();
        for (Map<String, Object> node : supportService.orgTree()) {
            String code = nvl(text(node.get("code")));
            String name = nvl(text(node.get("name")));
            if (!code.isBlank() && !name.isBlank()) {
                names.putIfAbsent(code, name);
            }
        }
        return names;
    }

    private static String text(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private WikiVOs.TopicVO toVO(WikiTopic row, Map<String, String> orgNames) {
        WikiVOs.TopicVO vo = new WikiVOs.TopicVO();
        vo.setId(String.valueOf(row.getId()));
        vo.setNo(row.getNo());
        vo.setName(row.getName());
        vo.setDescription(row.getDescription());
        vo.setOwnerName(row.getOwnerName());
        String orgCode = nvl(row.getOrgCode());
        String orgName = orgNames.get(orgCode);
        vo.setSpaceName(orgName == null || orgName.isBlank() ? orgCode : orgName);
        Integer count = row.getArticleCount();
        vo.setArticleCount(count == null ? 0 : count);
        vo.setUpdatedAt(row.getUpdatedAt() == null ? null : row.getUpdatedAt().toString());
        return vo;
    }

    private static Long parseId(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
