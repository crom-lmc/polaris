package com.laimengchao.sso.wiki.module.wiki.service;

import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;

import java.util.List;

/** 互动：收藏/点赞/评论/版本历史。收藏点赞按账号去重，重复调用即取消。 */
public interface WikiInteractionService {

    /** 返回切换后的状态。 */
    boolean toggleFavorite(Long articleId);

    boolean toggleLike(Long articleId);

    boolean isFavorite(Long articleId);

    boolean isLike(Long articleId);

    /** 我的收藏/我点赞的/我发布的；kind = favorite|like|published。 */
    List<WikiVOs.FavoriteVO> mine(String kind, String keyword, String spaceName, String author);

    List<WikiVOs.CommentVO> comments(Long articleId);

    WikiVOs.CommentVO comment(Long articleId, WikiRequests.CommentSaveRequest req);

    void deleteComment(Long id);

    /** 历史版本列表，仅知识上传人可查看。 */
    List<WikiVOs.VersionVO> versions(Long articleId);

    /** 回滚到指定历史版本，仅知识上传人且知识处于可编辑状态时可操作。 */
    void rollbackVersion(Long articleId, Long versionId);
}
