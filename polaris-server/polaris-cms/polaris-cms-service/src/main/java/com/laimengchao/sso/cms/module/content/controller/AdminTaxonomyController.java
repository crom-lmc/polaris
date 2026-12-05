package com.laimengchao.sso.cms.module.content.controller;

import com.laimengchao.sso.common.dto.CommonRequests.NameRequest;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.cms.module.content.dto.CategorySaveRequest;
import com.laimengchao.sso.cms.module.content.dto.TagVO;
import com.laimengchao.sso.cms.module.content.service.CategoryService;
import com.laimengchao.sso.cms.module.content.service.TagService;
import com.laimengchao.sso.cms.security.Permit;
import com.laimengchao.sso.common.security.PermissionCodes;
import jakarta.validation.Valid;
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

/** 分类与标签管理 */
@RestController
@RequestMapping("/api/cms")
@RequiredArgsConstructor
public class AdminTaxonomyController {

    private final CategoryService categoryService;
    private final TagService tagService;

    @GetMapping("/categories")
    @Permit(PermissionCodes.CATEGORY_VIEW)
    public R<List<TagVO>> categories() {
        return R.ok(categoryService.listAll());
    }

    @PostMapping("/categories")
    @Permit(PermissionCodes.CATEGORY_MANAGE)
    public R<Void> createCategory(@Valid @RequestBody CategorySaveRequest req) {
        categoryService.save(req);
        return R.ok();
    }

    @PutMapping("/categories/{id}")
    @Permit(PermissionCodes.CATEGORY_MANAGE)
    public R<Void> updateCategory(@PathVariable Long id, @Valid @RequestBody CategorySaveRequest req) {
        req.setId(id);
        categoryService.save(req);
        return R.ok();
    }

    @DeleteMapping("/categories/{id}")
    @Permit(PermissionCodes.CATEGORY_MANAGE)
    public R<Void> deleteCategory(@PathVariable Long id) {
        categoryService.delete(id);
        return R.ok();
    }

    /** 管理端分页：keyword/page/size 下推，返回 list/total。 */
    @GetMapping("/categories/page")
    @Permit(PermissionCodes.CATEGORY_VIEW)
    public R<R.Page<TagVO>> categoriesPage(@RequestParam(required = false) String keyword,
                                           @RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "10") int size) {
        return R.ok(categoryService.page(keyword, page, size));
    }

    @GetMapping("/tags")
    @Permit(PermissionCodes.TAG_VIEW)
    public R<List<TagVO>> tags(@RequestParam(required = false) String keyword) {
        return R.ok(tagService.listAll(keyword));
    }

    /** 管理端分页：keyword/page/size 下推，返回 list/total。 */
    @GetMapping("/tags/page")
    @Permit(PermissionCodes.TAG_VIEW)
    public R<R.Page<TagVO>> tagsPage(@RequestParam(required = false) String keyword,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size) {
        return R.ok(tagService.page(keyword, page, size));
    }

    @PostMapping("/tags")
    @Permit(PermissionCodes.TAG_MANAGE)
    public R<TagVO> createTag(@RequestBody NameRequest body) {
        return R.ok(tagService.create(body == null ? null : body.getName()));
    }

    @PutMapping("/tags/{id}")
    @Permit(PermissionCodes.TAG_MANAGE)
    public R<Void> renameTag(@PathVariable Long id, @RequestBody NameRequest body) {
        tagService.rename(id, body == null ? null : body.getName());
        return R.ok();
    }

    @DeleteMapping("/tags/{id}")
    @Permit(PermissionCodes.TAG_MANAGE)
    public R<Void> deleteTag(@PathVariable Long id) {
        tagService.delete(id);
        return R.ok();
    }
}
