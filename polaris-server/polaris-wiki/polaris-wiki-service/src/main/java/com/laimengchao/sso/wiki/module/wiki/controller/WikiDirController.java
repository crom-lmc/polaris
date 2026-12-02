package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.service.WikiDirService;
import com.laimengchao.sso.wiki.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 公开知识自建目录：浏览页只读，管理页按创建人维护。 */
@RestController
@RequestMapping("/api/wiki/dirs")
@RequiredArgsConstructor
public class WikiDirController {

    private final WikiDirService dirService;

    @GetMapping("/tree")
    @Permit(value = {PermissionCodes.WIKI_BROWSE_LIST, PermissionCodes.WIKI_ARTICLE_LIST})
    public R<?> tree() {
        return R.ok(dirService.tree());
    }

    @PostMapping
    @Permit(PermissionCodes.WIKI_DIR_EDIT)
    public R<?> create(@RequestBody WikiRequests.DirSaveRequest req) {
        return R.ok(dirService.create(req));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.WIKI_DIR_EDIT)
    public R<Void> rename(@PathVariable("id") Long id, @RequestBody WikiRequests.DirSaveRequest req) {
        dirService.rename(id, req);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.WIKI_DIR_EDIT)
    public R<Void> delete(@PathVariable("id") Long id) {
        dirService.delete(id);
        return R.ok();
    }
}
