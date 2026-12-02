package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.service.WikiArticleService;
import com.laimengchao.sso.wiki.module.wiki.service.WikiSupportService;
import com.laimengchao.sso.wiki.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 组织 / 当前人 / 附件 / 统计代理：不另造组织树与文件存储。 */
@RestController
@RequestMapping("/api/wiki")
@RequiredArgsConstructor
public class WikiSupportController {

    private final WikiSupportService supportService;
    private final WikiArticleService articleService;

    @GetMapping("/orgs/tree")
    @Permit(value = {PermissionCodes.WIKI_BROWSE_LIST, PermissionCodes.WIKI_ARTICLE_LIST,
            PermissionCodes.WIKI_ARTICLE_CREATE})
    public R<?> orgTree() {
        return R.ok(supportService.orgTree());
    }

    @GetMapping("/my-profile")
    @Permit(PermissionCodes.WIKI_ARTICLE_CREATE)
    public R<?> myProfile() {
        return R.ok(supportService.myProfile());
    }

    /** 附件上传代理：base64 走 FileApi.upload，业务表只存返回的 file_id。 */
    @PostMapping("/files/upload")
    @Permit(PermissionCodes.WIKI_ARTICLE_ATTACHMENT_UPLOAD)
    public R<?> upload(@RequestBody WikiRequests.UploadBodyRequest body) {
        return R.ok(supportService.upload(body));
    }

    @GetMapping("/stats/overview")
    @Permit(value = {PermissionCodes.WIKI_OVERVIEW_VIEW, PermissionCodes.WIKI_STATS_LIST})
    public R<?> overviewStats() {
        return R.ok(supportService.overviewStats());
    }

    /** 统计报表聚合：一次请求返回全部图表数据，避免同批知识重复扫描。 */
    @GetMapping("/stats/dashboard")
    @Permit(PermissionCodes.WIKI_STATS_LIST)
    public R<?> dashboardStats() {
        return R.ok(supportService.dashboardStats());
    }

    /** 概览聚合：统计卡、热门、最近更新一次返回，前端不再并发三次全表扫描。 */
    @GetMapping("/overview")
    @Permit(PermissionCodes.WIKI_OVERVIEW_VIEW)
    public R<?> overview(@RequestParam(value = "limit", defaultValue = "6") Integer limit) {
        return R.ok(articleService.overview(limit == null || limit < 1 ? 6 : Math.min(limit, 50)));
    }

    @GetMapping("/hot-articles")
    @Permit(value = {PermissionCodes.WIKI_OVERVIEW_VIEW, PermissionCodes.WIKI_BROWSE_LIST})
    public R<?> hotArticles(@RequestParam(value = "limit", defaultValue = "5") Integer limit) {
        return R.ok(articleService.hot(limit == null || limit < 1 ? 5 : Math.min(limit, 50)));
    }

    @GetMapping("/recent-articles")
    @Permit(value = {PermissionCodes.WIKI_OVERVIEW_VIEW, PermissionCodes.WIKI_BROWSE_LIST})
    public R<?> recentArticles(@RequestParam(value = "limit", defaultValue = "5") Integer limit) {
        return R.ok(articleService.recent(limit == null || limit < 1 ? 5 : Math.min(limit, 50)));
    }

    @GetMapping("/stats/trend")
    @Permit(PermissionCodes.WIKI_STATS_LIST)
    public R<?> trend() {
        return R.ok(supportService.trend());
    }

    @GetMapping("/stats/category")
    @Permit(PermissionCodes.WIKI_STATS_LIST)
    public R<?> categoryStats() {
        return R.ok(supportService.categoryStats());
    }

    /** 组织树角标用：当前可见的已发布授权知识按 org_code 精确计数。 */
    @GetMapping("/orgs/article-counts")
    @Permit(value = {PermissionCodes.WIKI_BROWSE_LIST, PermissionCodes.WIKI_ARTICLE_LIST})
    public R<?> orgArticleCounts() {
        return R.ok(supportService.orgArticleCounts());
    }

    @GetMapping("/stats/space")
    @Permit(PermissionCodes.WIKI_STATS_LIST)
    public R<?> spaceStats() {
        return R.ok(supportService.spaceStats());
    }

    @GetMapping("/stats/contributors")
    @Permit(PermissionCodes.WIKI_STATS_LIST)
    public R<?> contributors() {
        return R.ok(supportService.contributors());
    }
}
