package com.laimengchao.sso.wiki.module.wiki.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticle;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticleVersion;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiComment;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiDir;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiFavorite;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiLike;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiArticleMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiArticleVersionMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiCommentMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiDirMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiFavoriteMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiLikeMapper;
import com.laimengchao.sso.wiki.module.wiki.service.WikiInteractionService;
import com.laimengchao.sso.wiki.module.wiki.support.WikiAuditSupport;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import com.laimengchao.sso.wiki.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** 互动：收藏点赞按账号唯一（逻辑删除列参与唯一键），重复调用即取消并回写计数。 */
@Service
@RequiredArgsConstructor
public class WikiInteractionServiceImpl implements WikiInteractionService {

    private static final String VIS_PUBLIC = "PUBLIC";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String COMMENT_NORMAL = "NORMAL";

    private final WikiArticleMapper articleMapper;
    private final WikiFavoriteMapper favoriteMapper;
    private final WikiLikeMapper likeMapper;
    private final WikiCommentMapper commentMapper;
    private final WikiArticleVersionMapper versionMapper;
    private final WikiDirMapper dirMapper;
    private final DataScopeService dataScopeService;
    private final WikiAuditSupport auditSupport;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleFavorite(Long articleId) {
        WikiArticle article = visibleArticle(articleId);
        Long accountId = currentAccount();
        WikiFavorite row = favoriteMapper.selectOne(new LambdaQueryWrapper<WikiFavorite>()
                .eq(WikiFavorite::getArticleId, articleId)
                .eq(WikiFavorite::getAccountId, accountId));
        boolean favorite;
        if (row == null) {
            WikiFavorite n = new WikiFavorite();
            n.setArticleId(articleId);
            n.setAccountId(accountId);
            n.setOrgCode(nvl(article.getOrgCode()));
            favoriteMapper.insert(n);
            article.setFavoriteCount((article.getFavoriteCount() == null ? 0 : article.getFavoriteCount()) + 1);
            favorite = true;
        } else {
            favoriteMapper.deleteById(row.getId());
            article.setFavoriteCount(Math.max(0, (article.getFavoriteCount() == null ? 0 : article.getFavoriteCount()) - 1));
            favorite = false;
        }
        articleMapper.updateById(article);
        auditSupport.report(favorite ? "ARTICLE_FAVORITE" : "ARTICLE_UNFAVORITE",
                "WIKI_ARTICLE", String.valueOf(articleId), article.getTitle());
        return favorite;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleLike(Long articleId) {
        WikiArticle article = visibleArticle(articleId);
        Long accountId = currentAccount();
        WikiLike row = likeMapper.selectOne(new LambdaQueryWrapper<WikiLike>()
                .eq(WikiLike::getArticleId, articleId)
                .eq(WikiLike::getAccountId, accountId));
        boolean like;
        if (row == null) {
            WikiLike n = new WikiLike();
            n.setArticleId(articleId);
            n.setAccountId(accountId);
            n.setOrgCode(nvl(article.getOrgCode()));
            likeMapper.insert(n);
            article.setLikeCount((article.getLikeCount() == null ? 0 : article.getLikeCount()) + 1);
            like = true;
        } else {
            likeMapper.deleteById(row.getId());
            article.setLikeCount(Math.max(0, (article.getLikeCount() == null ? 0 : article.getLikeCount()) - 1));
            like = false;
        }
        articleMapper.updateById(article);
        auditSupport.report(like ? "ARTICLE_LIKE" : "ARTICLE_UNLIKE",
                "WIKI_ARTICLE", String.valueOf(articleId), article.getTitle());
        return like;
    }

    @Override
    public boolean isFavorite(Long articleId) {
        Long accountId = currentAccount();
        if (accountId == null) return false;
        return favoriteMapper.selectCount(new LambdaQueryWrapper<WikiFavorite>()
                .eq(WikiFavorite::getArticleId, articleId)
                .eq(WikiFavorite::getAccountId, accountId)) > 0;
    }

    @Override
    public boolean isLike(Long articleId) {
        Long accountId = currentAccount();
        if (accountId == null) return false;
        return likeMapper.selectCount(new LambdaQueryWrapper<WikiLike>()
                .eq(WikiLike::getArticleId, articleId)
                .eq(WikiLike::getAccountId, accountId)) > 0;
    }

    @Override
    public List<WikiVOs.FavoriteVO> mine(String kind, String keyword, String spaceName, String author) {
        Long accountId = currentAccount();
        if (accountId == null) return new ArrayList<>();
        List<WikiArticle> articles;
        String k = kind == null ? "favorite" : kind;
        if ("published".equals(k)) {
            articles = articleMapper.selectList(new LambdaQueryWrapper<WikiArticle>()
                    .eq(WikiArticle::getStatus, STATUS_PUBLISHED)
                    .eq(WikiArticle::getAuthorId, String.valueOf(accountId)));
        } else {
            List<Long> ids = "like".equals(k)
                    ? likeMapper.selectList(new LambdaQueryWrapper<WikiLike>()
                            .eq(WikiLike::getAccountId, accountId)).stream()
                            .map(WikiLike::getArticleId).collect(Collectors.toList())
                    : favoriteMapper.selectList(new LambdaQueryWrapper<WikiFavorite>()
                            .eq(WikiFavorite::getAccountId, accountId)).stream()
                            .map(WikiFavorite::getArticleId).collect(Collectors.toList());
            if (ids.isEmpty()) return new ArrayList<>();
            articles = articleMapper.selectBatchIds(ids);
        }
        return articles.stream()
                .filter(a -> STATUS_PUBLISHED.equals(a.getStatus()))
                .filter(this::articleVisible)
                .filter(a -> matches(a, keyword, spaceName, author))
                .sorted(Comparator.comparing(WikiArticle::getUpdatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(a -> toFavoriteVO(a, k))
                .collect(Collectors.toList());
    }

    @Override
    public List<WikiVOs.CommentVO> comments(Long articleId) {
        visibleArticle(articleId);
        return commentMapper.selectList(new LambdaQueryWrapper<WikiComment>()
                        .eq(WikiComment::getArticleId, articleId)
                        .eq(WikiComment::getStatus, COMMENT_NORMAL)
                        .orderByDesc(WikiComment::getCreatedAt))
                .stream().map(this::toCommentVO).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WikiVOs.CommentVO comment(Long articleId, WikiRequests.CommentSaveRequest req) {
        WikiArticle article = visibleArticle(articleId);
        if (req == null || req.getContent() == null || req.getContent().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "评论内容不能为空");
        }
        String content = req.getContent().trim();
        if (content.length() > 1000) {
            throw new BizException(ErrorCode.PARAM_ERROR, "评论内容不能超过 1000 字");
        }
        WikiComment row = new WikiComment();
        row.setArticleId(articleId);
        row.setAuthorName(nvl(AccountContext.getUsername()));
        row.setOrgCode(nvl(article.getOrgCode()));
        row.setContent(content);
        row.setLikes(0);
        row.setStatus(COMMENT_NORMAL);
        commentMapper.insert(row);
        auditSupport.report("COMMENT_CREATE", "WIKI_COMMENT", String.valueOf(row.getId()), article.getTitle());
        return toCommentVO(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteComment(Long id) {
        WikiComment row = id == null ? null : commentMapper.selectById(id);
        if (row == null) throw new BizException(WikiErrorCode.COMMENT_NOT_FOUND);
        String username = nvl(AccountContext.getUsername());
        if (!username.equals(nvl(row.getAuthorName()))) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅评论人可删除该评论");
        }
        commentMapper.deleteById(id);
        auditSupport.report("COMMENT_DELETE", "WIKI_COMMENT", String.valueOf(id), null);
    }

    @Override
    public List<WikiVOs.VersionVO> versions(Long articleId) {
        assertArticleOwner(articleId);
        return versionMapper.selectList(new LambdaQueryWrapper<WikiArticleVersion>()
                        .eq(WikiArticleVersion::getArticleId, articleId)
                        .orderByDesc(WikiArticleVersion::getVersion))
                .stream().map(v -> {
                    WikiVOs.VersionVO vo = new WikiVOs.VersionVO();
                    vo.setId(String.valueOf(v.getId()));
                    vo.setArticleId(String.valueOf(v.getArticleId()));
                    vo.setVersion(v.getVersion());
                    vo.setContent(v.getContentSnapshot());
                    vo.setSummary(v.getSummarySnapshot());
                    vo.setTemplateName(v.getTemplateName());
                    vo.setEditorName(v.getEditorName());
                    vo.setChangeNote(v.getChangeNote());
                    vo.setSource(v.getSource());
                    vo.setCreatedAt(v.getCreatedAt() == null ? null : v.getCreatedAt().toString());
                    return vo;
                }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rollbackVersion(Long articleId, Long versionId) {
        WikiArticle article = assertArticleOwner(articleId);
        if (!"DRAFT".equals(article.getStatus()) && !"ARCHIVED".equals(article.getStatus())) {
            throw new BizException(WikiErrorCode.ARTICLE_STATUS_INVALID, "已发布或审批中的知识不可回滚，请先下线");
        }
        WikiArticleVersion target = versionId == null ? null : versionMapper.selectById(versionId);
        if (target == null || !articleId.equals(target.getArticleId())) {
            throw new BizException(WikiErrorCode.ARTICLE_NOT_FOUND, "历史版本不存在");
        }
        article.setContent(target.getContentSnapshot());
        article.setSummary(target.getSummarySnapshot());
        if (target.getTemplateName() != null && !target.getTemplateName().isBlank()) {
            article.setTemplateName(target.getTemplateName());
        }
        article.setVersion((article.getVersion() == null ? 1 : article.getVersion()) + 1);
        articleMapper.updateById(article);

        WikiArticleVersion snapshot = new WikiArticleVersion();
        snapshot.setArticleId(articleId);
        snapshot.setVersion(article.getVersion());
        snapshot.setContentSnapshot(target.getContentSnapshot());
        snapshot.setSummarySnapshot(target.getSummarySnapshot());
        snapshot.setTemplateName(article.getTemplateName());
        snapshot.setEditorName(nvl(AccountContext.getUsername()));
        snapshot.setChangeNote("回滚至 V" + target.getVersion());
        snapshot.setSource("ROLLBACK");
        snapshot.setOrgCode(nvl(article.getOrgCode()));
        versionMapper.insert(snapshot);
        auditSupport.report("ARTICLE_ROLLBACK", "WIKI_ARTICLE", String.valueOf(articleId), article.getTitle());
    }

    /** 历史版本查看与回滚只认知识上传人：优先账号 ID，兼容存量按登录名落库的数据。 */
    private WikiArticle assertArticleOwner(Long articleId) {
        WikiArticle article = visibleArticle(articleId);
        Long accountId = AccountContext.getAccountId();
        String username = nvl(AccountContext.getUsername());
        String authorId = article.getAuthorId() == null ? "" : String.valueOf(article.getAuthorId());
        boolean owner = (accountId != null && !authorId.isBlank() && authorId.equals(String.valueOf(accountId)))
                || (!username.isBlank() && username.equals(nvl(article.getAuthorName())));
        if (!owner) throw new BizException(ErrorCode.FORBIDDEN, "仅知识上传人可查看或回滚历史版本");
        return article;
    }

    private WikiArticle visibleArticle(Long articleId) {
        WikiArticle a = articleId == null ? null : articleMapper.selectById(articleId);
        if (a == null) throw new BizException(WikiErrorCode.ARTICLE_NOT_FOUND);
        if (!articleVisible(a)) throw new BizException(ErrorCode.FORBIDDEN, "无权访问该知识");
        return a;
    }

    private boolean articleVisible(WikiArticle a) {
        return VIS_PUBLIC.equals(a.getVisibility()) || dataScopeService.canAccessOrg(a.getOrgCode());
    }

    /** 归属空间：公开知识取公开目录名，授权知识取部门名（spaceName）。列表展示与筛选口径一致。 */
    private String resolveSpaceName(WikiArticle a) {
        if (VIS_PUBLIC.equals(a.getVisibility()) && a.getDirId() != null) {
            WikiDir dir = dirMapper.selectById(a.getDirId());
            if (dir != null && dir.getName() != null && !dir.getName().isBlank()) {
                return dir.getName();
            }
        }
        return a.getSpaceName();
    }

    private boolean matches(WikiArticle a, String keyword, String spaceName, String author) {
        if (keyword != null && !keyword.isBlank()
                && !nvl(a.getTitle()).contains(keyword.trim())
                && !nvl(a.getNo()).contains(keyword.trim())) {
            return false;
        }
        if (spaceName != null && !spaceName.isBlank() && !nvl(resolveSpaceName(a)).contains(spaceName.trim())) return false;
        if (author != null && !author.isBlank() && !nvl(a.getAuthorName()).contains(author.trim())) return false;
        return true;
    }

    private WikiVOs.FavoriteVO toFavoriteVO(WikiArticle a, String kind) {
        WikiVOs.FavoriteVO vo = new WikiVOs.FavoriteVO();
        vo.setId(String.valueOf(a.getId()));
        vo.setNo(a.getNo());
        vo.setTitle(a.getTitle());
        vo.setCategory(a.getCategory());
        // 公开知识归属空间=公开目录名；授权知识=部门名（spaceName）。
        String spaceName = resolveSpaceName(a);
        vo.setSpaceName(spaceName == null ? "" : spaceName);
        vo.setAuthorName(a.getAuthorName());
        vo.setVisibility(a.getVisibility());
        vo.setUpdatedAt(a.getUpdatedAt() == null ? null : a.getUpdatedAt().toString());
        vo.setKind(kind);
        return vo;
    }

    private WikiVOs.CommentVO toCommentVO(WikiComment row) {
        WikiVOs.CommentVO vo = new WikiVOs.CommentVO();
        vo.setId(String.valueOf(row.getId()));
        vo.setArticleId(String.valueOf(row.getArticleId()));
        vo.setAuthorName(row.getAuthorName());
        vo.setContent(row.getContent());
        vo.setLikes(row.getLikes());
        vo.setStatus(row.getStatus());
        vo.setCreatedAt(row.getCreatedAt() == null ? null : row.getCreatedAt().toString());
        return vo;
    }

    private Long currentAccount() {
        return AccountContext.getAccountId();
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
