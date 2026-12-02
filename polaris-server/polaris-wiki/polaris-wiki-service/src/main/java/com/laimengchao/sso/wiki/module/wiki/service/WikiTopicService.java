package com.laimengchao.sso.wiki.module.wiki.service;

import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;

import java.util.List;

/** 专题专辑：维护文章与排序，展示时按数据权限过滤无权文章。 */
public interface WikiTopicService {

    List<WikiVOs.TopicVO> list(String keyword, String maintainer);

    WikiVOs.TopicVO detail(Long id);

    WikiVOs.TopicVO create(WikiRequests.TopicSaveRequest req);

    void update(Long id, WikiRequests.TopicSaveRequest req);

    void delete(Long id);

    /** 维护专题文章（含排序），整组覆盖。 */
    void saveArticles(Long id, List<String> articleIds);

    /** 可选文章：当前用户可见的已发布知识。 */
    List<WikiVOs.TopicArticleVO> articleOptions();
}
