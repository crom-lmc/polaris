package com.laimengchao.sso.wiki.module.wiki.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.wiki.common.BizNoService;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import com.laimengchao.sso.wiki.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticle;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiArticleVersion;
import com.laimengchao.sso.wiki.module.wiki.entity.WikiTemplate;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiArticleMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiArticleVersionMapper;
import com.laimengchao.sso.wiki.module.wiki.mapper.WikiTemplateMapper;
import com.laimengchao.sso.wiki.module.wiki.service.WikiArticleService;
import com.laimengchao.sso.wiki.module.wiki.service.WikiDirService;
import com.laimengchao.sso.wiki.module.wiki.service.WikiSupportService;
import com.laimengchao.sso.wiki.module.wiki.support.WikiApprovalInfoSupport;
import com.laimengchao.sso.wiki.module.wiki.support.WikiApprovalLauncher;
import com.laimengchao.sso.wiki.module.wiki.support.WikiAttachments;
import com.laimengchao.sso.wiki.module.wiki.support.WikiAuditSupport;
import com.laimengchao.sso.wiki.module.wiki.support.WikiPdfExporter;
import com.laimengchao.sso.wiki.module.wiki.support.WikiVisibilityScope;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import com.laimengchao.sso.wiki.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 知识条目核心：公开/授权双轨、草稿、审批回调与查询聚合。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WikiArticleServiceImpl implements WikiArticleService {

    private static final String VIS_PUBLIC = "PUBLIC";
    private static final String VIS_ORG = "ORG";
    private static final String VIS_SPECIFIED = "SPECIFIED";
    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_ARCHIVED = "ARCHIVED";
    private static final Set<String> FILE_CONTENT_TYPES = Set.of("PDF", "EXCEL", "PPT", "WORD");

    private final WikiArticleMapper articleMapper;
    private final WikiArticleVersionMapper versionMapper;
    private final WikiTemplateMapper templateMapper;
    private final WikiDirService dirService;
    private final WikiSupportService supportService;
    private final BizNoService bizNoService;
    private final DataScopeService dataScopeService;
    private final WikiAttachments attachments;
    private final WikiPdfExporter pdfExporter;
    private final WikiApprovalLauncher approvalLauncher;
    private final WikiApprovalInfoSupport approvalInfoSupport;
    private final WikiAuditSupport auditSupport;

    @Value("${wiki.internal-base-url:http://127.0.0.1:9016}")
    private String internalBaseUrl;

    @Override
    public R.Page<WikiVOs.ArticleVO> list(String view, String keyword, String category, String status,
                                          Long dirId, String orgCode, Integer current, Integer size) {
        int pageNo = current == null || current < 1 ? 1 : current;
        int pageSize = size == null || size < 1 ? 20 : Math.min(size, 200);
        Page<WikiArticle> page = new Page<>(pageNo, pageSize);
        boolean scoped = !"public".equalsIgnoreCase(view);

        LambdaQueryWrapper<WikiArticle> w = new LambdaQueryWrapper<WikiArticle>()
                // 列表只展示元信息：不查正文大字段，也不逐行调文件服务签附件 URL。
                .select(WikiArticle::getId, WikiArticle::getNo, WikiArticle::getTitle, WikiArticle::getSummary,
                        WikiArticle::getContentType, WikiArticle::getCategory, WikiArticle::getTemplateName,
                        WikiArticle::getTags, WikiArticle::getVisibility, WikiArticle::getSpecifiedOrgs,
                        WikiArticle::getOrgCode, WikiArticle::getSpaceName, WikiArticle::getAuthorId,
                        WikiArticle::getAuthorName, WikiArticle::getStatus, WikiArticle::getDirId,
                        WikiArticle::getViewCount, WikiArticle::getLikeCount, WikiArticle::getFavoriteCount,
                        WikiArticle::getVersion, WikiArticle::getTopFlag, WikiArticle::getUpdatedAt,
                        WikiArticle::getPublishedAt, WikiArticle::getCreatedAt);
        if (scoped) {
            List<String> roots = WikiVisibilityScope.roots(dataScopeService.currentScopeCode());
            // ORG 走归属组织前缀；SPECIFIED 走指定组织列表与当前数据范围的交集，两者先过滤再分页。
            WikiVisibilityScope.applyScoped(w, roots);
            if (orgCode != null && !orgCode.isBlank()) {
                w.likeRight(WikiArticle::getOrgCode, orgCode.trim());
            }
        } else {
            w.eq(WikiArticle::getVisibility, VIS_PUBLIC);
            if (dirId != null) {
                List<Long> ids = dirService.descendantIds(dirId);
                w.in(!ids.isEmpty(), WikiArticle::getDirId, ids);
            }
            if (status != null && !status.isBlank()) {
                w.eq(WikiArticle::getStatus, status.trim());
            } else {
                w.eq(WikiArticle::getStatus, STATUS_PUBLISHED);
            }
        }
        if (category != null && !category.isBlank()) {
            w.eq(WikiArticle::getCategory, category.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(WikiArticle::getTitle, kw)
                    .or().like(WikiArticle::getSummary, kw)
                    .or().like(WikiArticle::getNo, kw)
                    .or().like(WikiArticle::getTags, kw));
        }
        w.orderByDesc(WikiArticle::getTopFlag).orderByDesc(WikiArticle::getUpdatedAt);
        Page<WikiArticle> result = articleMapper.selectPage(page, w);
        List<WikiVOs.ArticleVO> rows = result.getRecords().stream()
                .map(r -> toVO(r, false)).collect(Collectors.toList());
        return R.Page.of(rows, result.getTotal());
    }

    @Override
    public WikiVOs.ArticleVO detail(Long id) {
        WikiArticle row = require(id);
        assertVisible(row);
        row.setViewCount((row.getViewCount() == null ? 0 : row.getViewCount()) + 1);
        articleMapper.updateById(row);
        auditSupport.report("ARTICLE_VIEW", "WIKI_ARTICLE", String.valueOf(id), row.getTitle());
        return toVO(row, true);
    }

    @Override
    public WikiVOs.DownloadVO download(Long id) {
        WikiArticle row = require(id);
        assertVisible(row);
        String title = nvl(row.getTitle());
        String contentType = nvl(row.getContentType());
        WikiVOs.DownloadVO vo = new WikiVOs.DownloadVO();
        if (FILE_CONTENT_TYPES.contains(contentType.toUpperCase())) {
            String fileId = firstFileId(row.getFileIds());
            if (fileId == null) {
                throw new BizException(WikiErrorCode.DOWNLOAD_FAILED, "该知识没有可下载的附件");
            }
            WikiVOs.AttachmentVO att = attachments.signDownload(fileId);
            vo.setType("URL");
            vo.setUrl(att.getUrl());
            vo.setFileName(att.getName());
        } else if ("MARKDOWN".equalsIgnoreCase(contentType) || "RICH_TEXT".equalsIgnoreCase(contentType)) {
            byte[] pdf = pdfExporter.export(title, contentType, row.getContent());
            vo.setType("PDF");
            vo.setContent(Base64.getEncoder().encodeToString(pdf));
            vo.setFileName(safeFileName(title) + ".pdf");
        } else {
            throw new BizException(WikiErrorCode.CONTENT_TYPE_INVALID);
        }
        auditSupport.report("ARTICLE_DOWNLOAD", "WIKI_ARTICLE", String.valueOf(id), title);
        return vo;
    }

    @Override
    public Long create(WikiRequests.ArticleSaveRequest req) {
        WikiArticle row = new WikiArticle();
        applyFields(row, req);
        WikiVOs.ProfileVO profile = supportService.myProfile();
        fillOwnerDefaults(row, profile);
        row.setNo(bizNoService.next(BizNoServiceImpl.TABLE_ARTICLE));
        // 公开知识免审批：保存即发布；授权知识仍落草稿走审批中心。
        boolean isPublic = VIS_PUBLIC.equals(row.getVisibility());
        row.setStatus(isPublic ? STATUS_PUBLISHED : STATUS_DRAFT);
        if (isPublic) row.setPublishedAt(LocalDateTime.now());
        row.setViewCount(0);
        row.setLikeCount(0);
        row.setFavoriteCount(0);
        row.setVersion(1);
        row.setTopFlag(req.getTopFlag() == null || req.getTopFlag() == 0 ? 0 : 1);
        resolveOrg(row, req, profile);
        articleMapper.insert(row);
        adjustTemplateUsage(row.getTemplateName(), 1);
        saveVersion(row, "CREATE", isPublic ? "新建公开知识（直接发布）" : "新建草稿");
        auditSupport.report("ARTICLE_CREATE", "WIKI_ARTICLE", String.valueOf(row.getId()), row.getTitle());
        return row.getId();
    }

    @Override
    public void update(Long id, WikiRequests.ArticleSaveRequest req) {
        WikiArticle row = require(id);
        // 统一口径：已发布/审批中不可编辑，下线(ARCHIVED)或草稿才可编辑。
        boolean wasPublic = VIS_PUBLIC.equals(row.getVisibility());
        ensureEditable(row);
        assertVisible(row);
        String oldTemplate = row.getTemplateName();
        applyFields(row, req);
        WikiVOs.ProfileVO profile = supportService.myProfile();
        fillOwnerDefaults(row, profile);
        resolveOrg(row, req, profile);
        row.setVersion((row.getVersion() == null ? 1 : row.getVersion()) + 1);
        articleMapper.updateById(row);
        if (!nvl(oldTemplate).equals(nvl(row.getTemplateName()))) {
            adjustTemplateUsage(oldTemplate, -1);
            adjustTemplateUsage(row.getTemplateName(), 1);
        }
        saveVersion(row, "MANUAL", wasPublic ? "编辑公开知识" : "编辑草稿");
        auditSupport.report("ARTICLE_UPDATE", "WIKI_ARTICLE", String.valueOf(id), row.getTitle());
    }

    @Override
    public void delete(Long id) {
        WikiArticle row = require(id);
        ensureEditable(row);
        assertVisible(row);
        articleMapper.deleteById(id);
        adjustTemplateUsage(row.getTemplateName(), -1);
        auditSupport.report("ARTICLE_DELETE", "WIKI_ARTICLE", String.valueOf(id), row.getTitle());
    }

    @Override
    public void changeStatus(Long id, String status) {
        WikiArticle row = require(id);
        if (!VIS_PUBLIC.equals(row.getVisibility())) {
            throw new BizException(WikiErrorCode.ARTICLE_STATUS_INVALID, "仅公开知识可直接发布或下线");
        }
        if (!STATUS_PUBLISHED.equals(status) && !STATUS_ARCHIVED.equals(status)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "目标状态不支持：" + status);
        }
        assertVisible(row);
        if (status.equals(row.getStatus())) return;
        row.setStatus(status);
        if (STATUS_PUBLISHED.equals(status)) row.setPublishedAt(LocalDateTime.now());
        row.setVersion((row.getVersion() == null ? 1 : row.getVersion()) + 1);
        articleMapper.updateById(row);
        saveVersion(row, "MANUAL", STATUS_PUBLISHED.equals(status) ? "直接发布" : "直接下线");
        auditSupport.report("ARTICLE_STATUS_CHANGE", "WIKI_ARTICLE", String.valueOf(id), status);
    }

    @Override
    public void submit(Long id, String bizType) {
        String type = bizType == null || bizType.isBlank()
                ? WikiApprovalInfoSupport.BIZ_PUBLISH : bizType.trim();
        if (!WikiApprovalInfoSupport.BIZ_PUBLISH.equals(type)
                && !WikiApprovalInfoSupport.BIZ_OFFLINE.equals(type)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "审批类型不支持：" + type);
        }
        WikiArticle row = require(id);
        if (VIS_PUBLIC.equals(row.getVisibility())) {
            throw new BizException(WikiErrorCode.ARTICLE_STATUS_INVALID, "公开知识无需审批，可直接发布或下线");
        }
        if (WikiApprovalInfoSupport.BIZ_OFFLINE.equals(type)) {
            if (!STATUS_PUBLISHED.equals(row.getStatus())) {
                throw new BizException(WikiErrorCode.ARTICLE_STATUS_INVALID, "仅已发布知识可提交下线审批");
            }
        } else {
            ensureDraft(row);
        }
        assertVisible(row);
        String beforeStatus = row.getStatus();
        Long applicantId = AccountContext.getAccountId();
        if (applicantId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "无法获取当前登录人，请重新登录后再提交审批");
        }

        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(type);
        dto.setBizId(String.valueOf(row.getId()));
        dto.setBizIdKind("DOC");
        dto.setBizNo(row.getNo());
        dto.setTitle((type.equals(WikiApprovalInfoSupport.BIZ_OFFLINE) ? "知识下线审批 · " : "知识发布审批 · ")
                + row.getTitle());
        dto.setApplicantId(applicantId);
        dto.setApplicantName(AccountContext.getUsername());
        dto.setCallbackUrl(internalBaseUrl + "/internal/wiki/approval-callback");
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("articleId", String.valueOf(row.getId()));
        form.put("no", row.getNo());
        form.put("title", row.getTitle());
        form.put("summary", row.getSummary());
        form.put("category", row.getCategory());
        form.put("visibility", row.getVisibility());
        form.put("orgCode", row.getOrgCode());
        form.put("contentType", row.getContentType());
        form.put("authorName", row.getAuthorName());
        form.put("ownerDept", row.getOwnerDept());
        // 审批节点审批人规则用 FIELD:dept:ORG；同时保留 ownerDept 供审批详情展示。
        form.put("dept", row.getOwnerDept());
        form.put("operatorType", type.equals(WikiApprovalInfoSupport.BIZ_OFFLINE) ? "OFFLINE" : "PUBLISH");
        dto.setFormData(form);

        row.setStatus(STATUS_PENDING);
        articleMapper.updateById(row);
        try {
            approvalLauncher.launch(() -> dto);
        } catch (RuntimeException e) {
            row.setStatus(beforeStatus);
            articleMapper.updateById(row);
            throw e;
        }
        auditSupport.report("ARTICLE_SUBMIT", "WIKI_ARTICLE", String.valueOf(id), type);
    }

    @Override
    public WikiVOs.ApprovalInfoVO approvalInfo(Long id) {
        WikiArticle row = require(id);
        assertVisible(row);
        return approvalInfoSupport.toVO(approvalInfoSupport.latest(String.valueOf(id),
                WikiApprovalInfoSupport.BIZ_PUBLISH, WikiApprovalInfoSupport.BIZ_OFFLINE));
    }

    @Override
    public void handleApprovalResult(String bizId, String bizType, Boolean approved, Integer result) {
        if (bizId == null || bizId.isBlank()) {
            return;
        }
        Long id;
        try {
            id = Long.valueOf(bizId.trim());
        } catch (NumberFormatException e) {
            log.warn("知识审批回调 bizId 非数字：{}", bizId);
            return;
        }
        WikiArticle row = articleMapper.selectById(id);
        if (row == null || !STATUS_PENDING.equals(row.getStatus())) {
            log.info("知识审批回调忽略：bizId={} status={}", bizId, row == null ? "-" : row.getStatus());
            return;
        }
        boolean pass = Boolean.TRUE.equals(approved) || (result != null && result == 1);
        if (pass) {
            boolean offline = WikiApprovalInfoSupport.BIZ_OFFLINE.equals(bizType);
            row.setStatus(offline ? STATUS_ARCHIVED : STATUS_PUBLISHED);
            if (!offline) {
                row.setPublishedAt(LocalDateTime.now());
            }
        } else {
            row.setStatus(STATUS_DRAFT);
        }
        articleMapper.updateById(row);
        saveVersion(row, "APPROVAL", pass ? "审批通过" : "审批驳回/撤回");
        auditSupport.report("ARTICLE_APPROVAL_CALLBACK", "WIKI_ARTICLE", bizId, row.getStatus());
    }

    @Override
    public WikiVOs.OverviewVO overview(Integer limit) {
        int size = limit == null || limit < 1 ? 6 : Math.min(limit, 50);
        WikiVOs.OverviewVO vo = new WikiVOs.OverviewVO();
        vo.setStats(supportService.overviewStats());
        vo.setHot(hot(size));
        vo.setRecent(recent(size));
        return vo;
    }

    @Override
    public List<WikiVOs.ArticleVO> hot(int limit) {
        return publishedSortedBy("viewCount", limit);
    }

    @Override
    public List<WikiVOs.ArticleVO> recent(int limit) {
        return publishedSortedBy("updatedAt", limit);
    }

    private List<WikiVOs.ArticleVO> publishedSortedBy(String field, int limit) {
        // 可见范围、排序和 Limit 全部下推 SQL：不再把全库已发布知识载入内存后再排序。
        LambdaQueryWrapper<WikiArticle> q = new LambdaQueryWrapper<WikiArticle>()
                .eq(WikiArticle::getStatus, STATUS_PUBLISHED)
                .select(WikiArticle::getId, WikiArticle::getNo, WikiArticle::getTitle, WikiArticle::getSummary,
                        WikiArticle::getContentType, WikiArticle::getCategory, WikiArticle::getTemplateName,
                        WikiArticle::getTags, WikiArticle::getVisibility, WikiArticle::getSpecifiedOrgs,
                        WikiArticle::getOrgCode, WikiArticle::getSpaceName, WikiArticle::getAuthorId,
                        WikiArticle::getAuthorName, WikiArticle::getStatus, WikiArticle::getDirId,
                        WikiArticle::getViewCount, WikiArticle::getLikeCount, WikiArticle::getFavoriteCount,
                        WikiArticle::getVersion, WikiArticle::getTopFlag, WikiArticle::getUpdatedAt,
                        WikiArticle::getPublishedAt, WikiArticle::getCreatedAt);
        WikiVisibilityScope.applyVisible(q, WikiVisibilityScope.roots(dataScopeService.currentScopeCode()));
        if ("updatedAt".equals(field)) {
            q.orderByDesc(WikiArticle::getUpdatedAt).orderByDesc(WikiArticle::getId);
        } else {
            q.orderByDesc(WikiArticle::getViewCount).orderByDesc(WikiArticle::getId);
        }
        Page<WikiArticle> page = articleMapper.selectPage(new Page<>(1, limit), q);
        return page.getRecords().stream().map(r -> toVO(r, false)).collect(Collectors.toList());
    }

    private void applyFields(WikiArticle row, WikiRequests.ArticleSaveRequest req) {
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "标题不能为空");
        }
        if (req.getContentType() == null || req.getContentType().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "内容形式不能为空");
        }
        row.setTitle(req.getTitle().trim());
        row.setSummary(req.getSummary() == null ? "" : req.getSummary());
        row.setContent(req.getContent() == null ? "" : req.getContent());
        row.setContentType(req.getContentType().trim());
        row.setFileIds(join(req.getFileIds()));
        row.setCategory(req.getCategory() == null ? "" : req.getCategory());
        row.setTemplateName(req.getTemplateName() == null ? "" : req.getTemplateName().trim());
        row.setTags(join(req.getTags()));
        row.setVisibility(req.getVisibility() == null || req.getVisibility().isBlank()
                ? VIS_PUBLIC : req.getVisibility().trim());
        row.setDirId(req.getDirId());
        row.setSpecifiedOrgs(join(req.getSpecifiedOrgs()));
        row.setSpaceName(req.getSpaceName() == null ? "" : req.getSpaceName());
        row.setTopFlag(req.getTopFlag() == null || req.getTopFlag() == 0 ? 0 : 1);
    }

    private void fillOwnerDefaults(WikiArticle row, WikiVOs.ProfileVO profile) {
        WikiVOs.ProfileVO p = profile == null ? new WikiVOs.ProfileVO() : profile;
        if (row.getAuthorId() == null || row.getAuthorId().isBlank()) {
            row.setAuthorId(nvl(p.getAccountId()));
        }
        String author = nvl(row.getAuthorName());
        if (author.isBlank()) {
            author = nvl(p.getDisplayName());
        }
        if (author.isBlank()) {
            author = nvl(p.getUsername());
        }
        if (author.isBlank()) {
            author = nvl(AccountContext.getUsername());
        }
        row.setAuthorName(author);
        String dept = nvl(row.getOwnerDept());
        if (dept.isBlank()) {
            dept = nvl(p.getDeptName());
        }
        row.setOwnerDept(dept);
    }

    private void resolveOrg(WikiArticle row, WikiRequests.ArticleSaveRequest req, WikiVOs.ProfileVO profile) {
        String root = scopeRoot();
        WikiVOs.ProfileVO p = profile == null ? new WikiVOs.ProfileVO() : profile;
        if (VIS_PUBLIC.equals(row.getVisibility())) {
            if (row.getDirId() == null) {
                throw new BizException(WikiErrorCode.PUBLIC_DIR_REQUIRED);
            }
            // 公开知识不按组织过滤，但审批仍要按申请人部门解析负责人，ownerDept 必须保留。
            row.setOrgCode(nvl(p.getOrgCode()).isEmpty() ? root : p.getOrgCode());
            row.setSpaceName("");
            return;
        }
        String org = req == null ? null : req.getOrgCode();
        if (org == null || org.isBlank()) {
            org = row.getOrgCode();
        }
        if (org == null || org.isBlank()) {
            org = p.getOrgCode();
        }
        if (org == null || org.isBlank()) {
            org = root;
        }
        if (org == null || org.isBlank()) {
            throw new BizException(WikiErrorCode.ORG_REQUIRED);
        }
        row.setOrgCode(org);
        if (row.getSpaceName() == null || row.getSpaceName().isBlank()) {
            row.setSpaceName(nvl(p.getDeptName()).isEmpty() ? org : p.getDeptName());
        }
        if (row.getOwnerDept() == null || row.getOwnerDept().isBlank()) {
            row.setOwnerDept(nvl(p.getDeptName()).isEmpty() ? org : p.getDeptName());
        }
        dataScopeService.assertCanAccessOrg(org);
    }

    private void ensureDraft(WikiArticle row) {
        if (!STATUS_DRAFT.equals(row.getStatus())) {
            throw new BizException(WikiErrorCode.ARTICLE_STATUS_INVALID, "仅草稿状态可编辑或删除");
        }
    }

    private void ensureEditable(WikiArticle row) {
        if (!STATUS_DRAFT.equals(row.getStatus()) && !STATUS_ARCHIVED.equals(row.getStatus())) {
            throw new BizException(WikiErrorCode.ARTICLE_STATUS_INVALID, "已发布或审批中的知识不可编辑或删除，请先下线");
        }
    }

    private void assertVisible(WikiArticle row) {
        if (VIS_ORG.equals(row.getVisibility())) {
            dataScopeService.assertCanAccessOrg(row.getOrgCode());
        } else if (VIS_SPECIFIED.equals(row.getVisibility())) {
            boolean allowed = split(row.getSpecifiedOrgs()).stream().anyMatch(dataScopeService::canAccessOrg);
            if (!allowed) {
                throw new BizException(ErrorCode.FORBIDDEN, "当前组织不在该知识的可见范围内");
            }
        }
    }

    private String firstFileId(String fileIds) {
        if (fileIds == null || fileIds.isBlank()) return null;
        for (String raw : fileIds.split(",")) {
            String id = raw == null ? "" : raw.trim();
            if (!id.isEmpty()) return id;
        }
        return null;
    }

    private String safeFileName(String name) {
        String s = (name == null ? "" : name).replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
        if (s.isEmpty()) s = "知识文档";
        return s.length() > 80 ? s.substring(0, 80) : s;
    }

    private WikiArticle require(Long id) {
        WikiArticle row = id == null ? null : articleMapper.selectById(id);
        if (row == null) {
            throw new BizException(WikiErrorCode.ARTICLE_NOT_FOUND);
        }
        return row;
    }

    private void saveVersion(WikiArticle row, String source, String note) {
        WikiArticleVersion v = new WikiArticleVersion();
        v.setArticleId(row.getId());
        v.setVersion(row.getVersion() == null ? 1 : row.getVersion());
        v.setContentSnapshot(row.getContent());
        v.setSummarySnapshot(row.getSummary());
        v.setTemplateName(row.getTemplateName());
        v.setEditorName(nvl(AccountContext.getUsername()));
        v.setChangeNote(note);
        v.setSource(source);
        v.setOrgCode(nvl(row.getOrgCode()));
        versionMapper.insert(v);
    }

    private WikiVOs.ArticleVO toVO(WikiArticle row, boolean signFiles) {
        WikiVOs.ArticleVO vo = new WikiVOs.ArticleVO();
        vo.setId(String.valueOf(row.getId()));
        vo.setNo(row.getNo());
        vo.setTitle(row.getTitle());
        vo.setAuthorId(row.getAuthorId() == null ? null : String.valueOf(row.getAuthorId()));
        vo.setSummary(row.getSummary());
        vo.setContent(row.getContent());
        vo.setContentType(row.getContentType());
        vo.setCategory(row.getCategory());
        vo.setTemplateName(row.getTemplateName() == null ? "" : row.getTemplateName());
        vo.setTags(split(row.getTags()));
        vo.setVisibility(row.getVisibility());
        vo.setSpecifiedOrgs(split(row.getSpecifiedOrgs()));
        vo.setOrgCode(row.getOrgCode());
        vo.setSpaceName(row.getSpaceName());
        vo.setAuthorName(row.getAuthorName());
        vo.setStatus(row.getStatus());
        vo.setDirId(row.getDirId() == null ? null : String.valueOf(row.getDirId()));
        vo.setViewCount(row.getViewCount());
        vo.setLikeCount(row.getLikeCount());
        vo.setFavoriteCount(row.getFavoriteCount());
        vo.setVersion(row.getVersion());
        vo.setTop(row.getTopFlag() != null && row.getTopFlag() == 1);
        vo.setUpdatedAt(row.getUpdatedAt() == null ? null : row.getUpdatedAt().toString());
        vo.setPublishedAt(row.getPublishedAt() == null ? null : row.getPublishedAt().toString());
        if (signFiles) {
            vo.setAttachments(attachments.sign(row.getFileIds()));
        }
        return vo;
    }

    /** 模板使用次数：按模板名原子增减，删除/换模板不重复计数，下限 0。 */
    private void adjustTemplateUsage(String name, int delta) {
        if (name == null || name.isBlank()) return;
        LambdaUpdateWrapper<WikiTemplate> w = new LambdaUpdateWrapper<>();
        w.eq(WikiTemplate::getName, name.trim());
        if (delta >= 0) {
            w.setSql("used_count = IFNULL(used_count, 0) + " + delta);
        } else {
            w.setSql("used_count = GREATEST(IFNULL(used_count, 0) - " + (-delta) + ", 0)");
        }
        try {
            templateMapper.update(null, w);
        } catch (Exception e) {
            log.warn("更新模板使用次数失败 name={} delta={}", name, delta, e);
        }
    }

    private static String join(List<String> values) {
        return values == null || values.isEmpty() ? "" :
                values.stream().filter(v -> v != null && !v.isBlank()).collect(Collectors.joining(","));
    }

    private static List<String> split(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ArrayList<>();
        }
        return Arrays.stream(raw.split(",")).map(String::trim).filter(v -> !v.isEmpty()).collect(Collectors.toList());
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private String currentAccountIdStr() {
        Long id = AccountContext.getAccountId();
        return id == null ? "" : String.valueOf(id);
    }

    private String scopeRoot() {
        List<String> roots = scopeRoots(dataScopeService.currentScopeCode());
        return roots.isEmpty() ? "" : roots.get(0);
    }

    private static List<String> scopeRoots(String scope) {
        if (scope == null || scope.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(scope.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }
}
