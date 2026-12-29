package com.laimengchao.sso.ai.module.ai.service.impl;

import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiKnowledgeChunk;
import com.laimengchao.sso.ai.module.ai.service.DocumentService;
import com.laimengchao.sso.ai.module.ai.support.AclSupport;
import com.laimengchao.sso.ai.module.ai.support.OrgNameSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 读取命中文档的源系统原文。只按已同步切片的 ACL 放行，不绕过权限；
 * 源库无记录或越权时返回 null，前端继续以摘要引用展示。
 */
@Service
@RequiredArgsConstructor
public class DocumentServiceImpl implements DocumentService {

    private final JdbcTemplate jdbcTemplate;
    private final AclSupport aclSupport;
    private final OrgNameSupport orgNameSupport;

    @Override
    public AiResponses.DocumentVO findOriginal(String sourceKey, String sourceId) {
        if (sourceKey == null || sourceId == null || sourceId.isBlank()) {
            return null;
        }
        Set<String> roots = aclSupport.currentRoots();
        switch (sourceKey) {
            case "wiki":
                return fromWiki(sourceId, roots);
            case "cms":
                return fromCms(sourceId, roots);
            default:
                return null;
        }
    }

    private AiResponses.DocumentVO fromWiki(String sourceId, Set<String> roots) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, title, content, content_type, template_name, category, author_name, "
                        + "visibility, specified_orgs, org_code, file_ids "
                        + "FROM polaris_wiki.wiki_article WHERE deleted=0 AND status='PUBLISHED' AND id=? LIMIT 1",
                sourceId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        String rawVisibility = str(row, "visibility").toUpperCase(java.util.Locale.ROOT);
        String visibility = switch (rawVisibility) {
            case "PUBLIC", "SPECIFIED" -> rawVisibility;
            default -> "ORG";
        };
        String org = str(row, "org_code");
        String specified = str(row, "specified_orgs");
        if (!visible(visibility, org, specified, roots)) {
            return null;
        }
        String acl = "PUBLIC".equals(visibility) ? "全员可见"
                : ("SPECIFIED".equals(visibility) && !specified.isEmpty()
                        ? "指定组织：" + specified : "组织：" + org);
        List<String> meta = new ArrayList<>();
        if (!str(row, "template_name").isEmpty()) meta.add("模板：" + str(row, "template_name"));
        if (!str(row, "author_name").isEmpty()) meta.add("作者：" + str(row, "author_name"));
        if (!str(row, "category").isEmpty()) meta.add("分类：" + str(row, "category"));
        return AiResponses.DocumentVO.builder()
                .sourceKey("wiki")
                .sourceId(sourceId)
                .title(str(row, "title"))
                .location("原文")
                .aclTags(orgNameSupport.display(acl))
                .contentType(str(row, "content_type").isEmpty() ? "RICH_TEXT" : str(row, "content_type"))
                .content(str(row, "content"))
                .sourceUrl("https://polaris-wiki.laimengchao.site/browse?openId=" + sourceId)
                .meta(meta)
                .fileIds(splitIds(str(row, "file_ids")))
                .build();
    }

    private AiResponses.DocumentVO fromCms(String sourceId, Set<String> roots) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, title, content, content_type, org_code FROM cms.cms_article "
                        + "WHERE deleted=0 AND status=3 AND id=? LIMIT 1",
                sourceId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        String org = str(row, "org_code");
        if (!visible("PUBLIC", org, "", roots)) {
            return null;
        }
        return AiResponses.DocumentVO.builder()
                .sourceKey("cms")
                .sourceId(sourceId)
                .title(str(row, "title"))
                .location("原文")
                .aclTags("全员可见")
                .contentType(str(row, "content_type").isEmpty() ? "RICH_TEXT" : str(row, "content_type"))
                .content(str(row, "content"))
                .sourceUrl("https://polaris-cms.laimengchao.site/articles/" + sourceId + "/edit")
                .meta(new ArrayList<>())
                .fileIds(List.of())
                .build();
    }

    private boolean visible(String visibility, String org, String specified, Set<String> roots) {
        AiKnowledgeChunk probe = new AiKnowledgeChunk();
        probe.setVisibility(visibility);
        probe.setAclOrgCode(org);
        probe.setSpecifiedOrgs(specified);
        return aclSupport.visible(probe, roots);
    }

    private String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private List<String> splitIds(String raw) {
        if (raw.isEmpty()) return List.of();
        return Arrays.stream(raw.split("[,，]"))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
