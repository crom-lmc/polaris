package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.wiki.module.wiki.dto.TopicArticlesSaveRequest;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.service.WikiTopicService;
import com.laimengchao.sso.wiki.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 专题专辑：列表只读，维护需 WIKI_TOPIC_EDIT。 */
@RestController
@RequestMapping("/api/wiki/topics")
@RequiredArgsConstructor
public class WikiTopicController {

    private final WikiTopicService topicService;

    @GetMapping
    @Permit(PermissionCodes.WIKI_TOPIC_LIST)
    public R<?> list(@RequestParam(value = "keyword", required = false) String keyword,
                     @RequestParam(value = "maintainer", required = false) String maintainer) {
        return R.ok(topicService.list(keyword, maintainer));
    }

    @GetMapping("/article-options")
    @Permit(value = {PermissionCodes.WIKI_TOPIC_LIST, PermissionCodes.WIKI_TOPIC_EDIT})
    public R<?> articleOptions() {
        return R.ok(topicService.articleOptions());
    }

    @GetMapping("/{id}")
    @Permit(PermissionCodes.WIKI_TOPIC_LIST)
    public R<?> detail(@PathVariable("id") Long id) {
        return R.ok(topicService.detail(id));
    }

    @PostMapping
    @Permit(PermissionCodes.WIKI_TOPIC_EDIT)
    public R<?> create(@RequestBody WikiRequests.TopicSaveRequest req) {
        return R.ok(topicService.create(req));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.WIKI_TOPIC_EDIT)
    public R<Void> update(@PathVariable("id") Long id, @RequestBody WikiRequests.TopicSaveRequest req) {
        topicService.update(id, req);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.WIKI_TOPIC_EDIT)
    public R<Void> delete(@PathVariable("id") Long id) {
        topicService.delete(id);
        return R.ok();
    }

    @PutMapping("/{id}/articles")
    @Permit(PermissionCodes.WIKI_TOPIC_EDIT)
    public R<Void> saveArticles(@PathVariable("id") Long id, @RequestBody TopicArticlesSaveRequest articleIds) {
        topicService.saveArticles(id, articleIds);
        return R.ok();
    }
}
