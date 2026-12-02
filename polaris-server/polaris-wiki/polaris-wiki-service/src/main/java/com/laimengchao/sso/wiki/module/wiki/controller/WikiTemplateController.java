package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.common.dto.CommonRequests.ToggleRequest;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.service.WikiTemplateService;
import com.laimengchao.sso.wiki.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


/** 知识模板：正文模板按富文本/Markdown 所见即所得维护，模板维护不改已发布知识。 */
@RestController
@RequestMapping("/api/wiki/templates")
@RequiredArgsConstructor
public class WikiTemplateController {

    private final WikiTemplateService templateService;

    @GetMapping
    @Permit(PermissionCodes.WIKI_TEMPLATE_LIST)
    public R<?> list(@RequestParam(value = "keyword", required = false) String keyword,
                     @RequestParam(value = "enabled", required = false) Boolean enabled) {
        return R.ok(templateService.list(keyword, enabled));
    }

    @GetMapping("/options")
    @Permit(value = {PermissionCodes.WIKI_TEMPLATE_LIST, PermissionCodes.WIKI_ARTICLE_CREATE})
    public R<?> options() {
        return R.ok(templateService.options());
    }

    @PostMapping
    @Permit(PermissionCodes.WIKI_TEMPLATE_EDIT)
    public R<?> create(@RequestBody WikiRequests.TemplateSaveRequest req) {
        return R.ok(templateService.create(req));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.WIKI_TEMPLATE_EDIT)
    public R<Void> update(@PathVariable("id") Long id, @RequestBody WikiRequests.TemplateSaveRequest req) {
        templateService.update(id, req);
        return R.ok();
    }

    @PatchMapping("/{id}/enabled")
    @Permit(PermissionCodes.WIKI_TEMPLATE_EDIT)
    public R<Void> toggle(@PathVariable("id") Long id, @RequestBody ToggleRequest body) {
        templateService.toggle(id, body == null ? null : body.getEnabled());
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.WIKI_TEMPLATE_EDIT)
    public R<Void> delete(@PathVariable("id") Long id) {
        templateService.delete(id);
        return R.ok();
    }
}
