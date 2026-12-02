package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.service.WikiInteractionService;
import com.laimengchao.sso.wiki.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 互动：收藏/点赞/评论/版本历史。 */
@RestController
@RequestMapping("/api/wiki")
@RequiredArgsConstructor
public class WikiInteractionController {

    private final WikiInteractionService interactionService;

    @PostMapping("/articles/{id}/favorite")
    @Permit(PermissionCodes.WIKI_FAVORITE_EDIT)
    public R<Map<String, Boolean>> favorite(@PathVariable("id") Long id) {
        return R.ok(Map.of("active", interactionService.toggleFavorite(id)));
    }

    @PostMapping("/articles/{id}/like")
    @Permit(PermissionCodes.WIKI_FAVORITE_EDIT)
    public R<Map<String, Boolean>> like(@PathVariable("id") Long id) {
        return R.ok(Map.of("active", interactionService.toggleLike(id)));
    }

    @GetMapping("/articles/{id}/favorite")
    @Permit(value = {PermissionCodes.WIKI_BROWSE_LIST, PermissionCodes.WIKI_ARTICLE_LIST})
    public R<Map<String, Boolean>> favoriteState(@PathVariable("id") Long id) {
        return R.ok(Map.of("favorite", interactionService.isFavorite(id),
                "like", interactionService.isLike(id)));
    }

    @GetMapping("/favorites")
    @Permit(PermissionCodes.WIKI_FAVORITE_LIST)
    public R<?> favorites(@RequestParam(value = "kind", defaultValue = "favorite") String kind,
                          @RequestParam(value = "keyword", required = false) String keyword,
                          @RequestParam(value = "spaceName", required = false) String spaceName,
                          @RequestParam(value = "author", required = false) String author) {
        return R.ok(interactionService.mine(kind, keyword, spaceName, author));
    }

    @GetMapping("/articles/{id}/comments")
    @Permit(value = {PermissionCodes.WIKI_BROWSE_LIST, PermissionCodes.WIKI_ARTICLE_LIST})
    public R<?> comments(@PathVariable("id") Long id) {
        return R.ok(interactionService.comments(id));
    }

    @PostMapping("/articles/{id}/comments")
    @Permit(PermissionCodes.WIKI_FAVORITE_EDIT)
    public R<?> comment(@PathVariable("id") Long id, @RequestBody WikiRequests.CommentSaveRequest req) {
        return R.ok(interactionService.comment(id, req));
    }

    @DeleteMapping("/comments/{id}")
    @Permit(PermissionCodes.WIKI_FAVORITE_EDIT)
    public R<Void> deleteComment(@PathVariable("id") Long id) {
        interactionService.deleteComment(id);
        return R.ok();
    }

    @GetMapping("/articles/{id}/versions")
    @Permit(value = {PermissionCodes.WIKI_ARTICLE_LIST, PermissionCodes.WIKI_BROWSE_LIST})
    public R<?> versions(@PathVariable("id") Long id) {
        return R.ok(interactionService.versions(id));
    }

    @PostMapping("/articles/{articleId}/versions/{versionId}/rollback")
    @Permit(PermissionCodes.WIKI_ARTICLE_EDIT)
    public R<Void> rollback(@PathVariable("articleId") Long articleId, @PathVariable("versionId") Long versionId) {
        interactionService.rollbackVersion(articleId, versionId);
        return R.ok();
    }
}
