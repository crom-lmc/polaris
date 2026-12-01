package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.module.wiki.service.WikiArticleService;
import com.laimengchao.sso.wiki.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 知识浏览：隐藏草稿入口，公开 tab 只看已发布，授权 tab 由服务端数据范围过滤。 */
@RestController
@RequestMapping("/api/wiki/browse")
@RequiredArgsConstructor
public class WikiBrowseController {

    private final WikiArticleService articleService;

    @GetMapping("/articles")
    @Permit(PermissionCodes.WIKI_BROWSE_LIST)
    public R<?> list(@RequestParam(value = "view", defaultValue = "public") String view,
                     @RequestParam(value = "keyword", required = false) String keyword,
                     @RequestParam(value = "category", required = false) String category,
                     @RequestParam(value = "dirId", required = false) Long dirId,
                     @RequestParam(value = "orgCode", required = false) String orgCode,
                     @RequestParam(value = "current", defaultValue = "1") Integer current,
                     @RequestParam(value = "size", defaultValue = "20") Integer size) {
        // 浏览页不接收 status：公开知识固定 PUBLISHED，授权知识也只展示已发布内容。
        return R.ok(articleService.list(view, keyword, category, "PUBLISHED", dirId, orgCode, current, size));
    }

    @GetMapping("/articles/{id}")
    @Permit(PermissionCodes.WIKI_BROWSE_LIST)
    public R<?> detail(@PathVariable("id") Long id) {
        var vo = articleService.detail(id);
        if (!"PUBLISHED".equals(vo.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "该知识尚未发布，无法浏览");
        }
        return R.ok(vo);
    }
}
