package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.common.dto.CommonRequests.BizTypeRequest;

import com.laimengchao.sso.common.dto.CommonRequests.StatusChangeRequest;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.service.WikiArticleService;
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


/** 知识管理：草稿、审批提交与审批信息反查。列表写入权限与浏览页分离。 */
@RestController
@RequestMapping("/api/wiki/articles")
@RequiredArgsConstructor
public class WikiArticleController {

    private final WikiArticleService articleService;

    @GetMapping
    @Permit(PermissionCodes.WIKI_ARTICLE_LIST)
    public R<?> list(@RequestParam(value = "view", defaultValue = "public") String view,
                     @RequestParam(value = "keyword", required = false) String keyword,
                     @RequestParam(value = "category", required = false) String category,
                     @RequestParam(value = "status", required = false) String status,
                     @RequestParam(value = "dirId", required = false) Long dirId,
                     @RequestParam(value = "orgCode", required = false) String orgCode,
                     @RequestParam(value = "current", defaultValue = "1") Integer current,
                     @RequestParam(value = "size", defaultValue = "20") Integer size) {
        return R.ok(articleService.list(view, keyword, category, status, dirId, orgCode, current, size));
    }

    @GetMapping("/{id}")
    @Permit(PermissionCodes.WIKI_ARTICLE_LIST)
    public R<?> detail(@PathVariable("id") Long id) {
        return R.ok(articleService.detail(id));
    }

    @PostMapping
    @Permit(PermissionCodes.WIKI_ARTICLE_CREATE)
    public R<?> create(@RequestBody WikiRequests.ArticleSaveRequest req) {
        return R.ok(articleService.create(req));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.WIKI_ARTICLE_EDIT)
    public R<Void> update(@PathVariable("id") Long id, @RequestBody WikiRequests.ArticleSaveRequest req) {
        articleService.update(id, req);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.WIKI_ARTICLE_DELETE)
    public R<Void> delete(@PathVariable("id") Long id) {
        articleService.delete(id);
        return R.ok();
    }

    /** 公开知识直接发布/下线，不走审批；status 传 PUBLISHED 或 ARCHIVED。 */
    @PostMapping("/{id}/status")
    @Permit(PermissionCodes.WIKI_ARTICLE_SUBMIT)
    public R<Void> changeStatus(@PathVariable("id") Long id, @RequestBody StatusChangeRequest body) {
        articleService.changeStatus(id, body == null ? null : body.getStatus());
        return R.ok();
    }

    /** bizType 不传时默认发布审批；下线审批传 wiki.article.offline。 */
    @PostMapping("/{id}/submit")
    @Permit(PermissionCodes.WIKI_ARTICLE_SUBMIT)
    public R<Void> submit(@PathVariable("id") Long id, @RequestBody(required = false) BizTypeRequest body) {
        String bizType = body == null ? null : body.getBizType();
        articleService.submit(id, bizType);
        return R.ok();
    }

    /** 未发起过审批返回 data=null，不报错。 */
    @GetMapping("/{id}/approval")
    @Permit(PermissionCodes.WIKI_ARTICLE_LIST)
    public R<?> approval(@PathVariable("id") Long id) {
        return R.ok(articleService.approvalInfo(id));
    }

    /** 知识下载：附件返回 DOWNLOAD 签名直链，正文类返回 PDF base64。 */
    @GetMapping("/{id}/download")
    @Permit(PermissionCodes.WIKI_ARTICLE_LIST)
    public R<?> download(@PathVariable("id") Long id) {
        return R.ok(articleService.download(id));
    }
}
