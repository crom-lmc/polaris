package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiKnowledgeChunk;
import com.laimengchao.sso.ai.module.ai.entity.AiPolicyDocument;
import com.laimengchao.sso.ai.module.ai.entity.AiSourceConfig;
import com.laimengchao.sso.ai.module.ai.entity.AiSyncLog;
import com.laimengchao.sso.ai.module.ai.mapper.AiKnowledgeChunkMapper;
import com.laimengchao.sso.ai.module.ai.mapper.AiPolicyDocumentMapper;
import com.laimengchao.sso.ai.module.ai.mapper.AiSyncLogMapper;
import com.laimengchao.sso.ai.module.ai.service.KnowledgeSyncService;
import com.laimengchao.sso.ai.module.ai.service.SourceConfigService;
import com.laimengchao.sso.ai.module.ai.support.AclSupport;
import com.laimengchao.sso.ai.module.ai.support.OrgNameSupport;
import com.laimengchao.sso.ai.module.ai.support.TextSupport;
import com.laimengchao.sso.common.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * 知识同步调度实现：按配置水位增量采集 wiki / CMS / 制度文件 / 业务库只读摘要，
 * 切片入库时绑定 ACL 权限标签；单源失败记日志、不阻塞其他源与在线问答。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeSyncServiceImpl implements KnowledgeSyncService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String DEFAULT_CURSOR = "2020-01-01 00:00:00";
    private static final int CHUNK_CHARS = 600;
    /** 单次调度最多追赶的批次数，确保存量数据可在一个调度周期内追平。 */
    private static final int MAX_BATCHES_PER_RUN = 400;

    private final SourceConfigService sourceConfigService;
    private final AiKnowledgeChunkMapper chunkMapper;
    private final AiPolicyDocumentMapper policyMapper;
    private final AiSyncLogMapper syncLogMapper;
    private final JdbcTemplate jdbcTemplate;
    private final TextSupport textSupport;
    private final AclSupport aclSupport;
    private final OrgNameSupport orgNameSupport;

    @Value("${ai.sync-batch-size:200}")
    private int batchSize;

    private final ConcurrentHashMap<String, AtomicBoolean> running = new ConcurrentHashMap<>();

    @Override
    public void sync(String sourceKey, String triggerType) {
        AiSourceConfig cfg = sourceConfigService.require(sourceKey);
        if (!Boolean.TRUE.equals(cfg.getEnabled())) {
            if ("MANUAL".equals(triggerType)) {
                throw new BizException(com.laimengchao.sso.common.ErrorCode.BIZ_ERROR,
                        cfg.getName() + " 已停用，请先启用后再同步");
            }
            return;
        }
        AtomicBoolean flag = running.computeIfAbsent(sourceKey, k -> new AtomicBoolean(false));
        if (!flag.compareAndSet(false, true)) {
            if ("MANUAL".equals(triggerType)) {
                throw new BizException(com.laimengchao.sso.common.ErrorCode.BIZ_ERROR,
                        cfg.getName() + " 正在同步中，请稍后重试");
            }
            return;
        }
        LocalDateTime started = LocalDateTime.now();
        AiSyncLog logRow = new AiSyncLog();
        logRow.setSourceKey(sourceKey);
        logRow.setTriggerType(triggerType == null ? "SCHEDULE" : triggerType);
        logRow.setStatus("RUNNING");
        logRow.setStartedAt(started);
        logRow.setOrgCode(cfg.getOrgCode());
        syncLogMapper.insert(logRow);
        try {
            SyncResult result = switch (sourceKey) {
                case "wiki" -> syncWiki(cfg);
                case "cms" -> syncCms(cfg);
                case "policy" -> syncPolicy(cfg);
                case "summary" -> syncSummary(cfg);
                default -> throw new BizException(com.laimengchao.sso.common.ErrorCode.BIZ_ERROR,
                        "未实现知识源同步：" + sourceKey);
            };
            int total = Math.toIntExact(chunkMapper.selectCount(new LambdaQueryWrapper<AiKnowledgeChunk>()
                    .eq(AiKnowledgeChunk::getSourceKey, sourceKey)));
            sourceConfigService.updateStats(sourceKey, total, LocalDateTime.now(), result.cursor());
            logRow.setStatus("SUCCESS");
            logRow.setAdded(result.added());
            logRow.setRemoved(result.removed());
            logRow.setMessage("新增/更新 " + result.added() + " 段，游标 " + result.cursor());
        } catch (Exception e) {
            log.warn("知识源同步失败：source={} err={}", sourceKey, e.getMessage());
            logRow.setStatus("FAILED");
            logRow.setMessage(truncate(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), 450));
        } finally {
            try {
                sourceConfigService.markSyncResult(sourceKey, "SUCCESS".equals(logRow.getStatus()));
            } catch (Exception e) {
                log.warn("知识源同步状态回写失败：source={} err={}", sourceKey, e.getMessage());
            }
            logRow.setFinishedAt(LocalDateTime.now());
            syncLogMapper.updateById(logRow);
            flag.set(false);
        }
        if ("MANUAL".equals(triggerType) && "FAILED".equals(logRow.getStatus())) {
            throw new BizException(com.laimengchao.sso.common.ErrorCode.BIZ_ERROR,
                    "同步失败：" + logRow.getMessage());
        }
    }

    @Override
    public void syncAll(String triggerType) {
        for (AiSourceConfig cfg : sourceConfigService.listAll()) {
            if (Boolean.TRUE.equals(cfg.getEnabled())) {
                sync(cfg.getSourceKey(), triggerType);
            }
        }
    }

    @Override
    public AiResponses.PageResult<AiResponses.ChunkVO> chunks(String keyword, long page, long size) {
        Page<AiKnowledgeChunk> p = new Page<>(Math.max(1, page), Math.min(200, Math.max(1, size)));
        LambdaQueryWrapper<AiKnowledgeChunk> w = new LambdaQueryWrapper<>();
        Set<String> roots = aclSupport.currentRoots();
        aclSupport.applyChunkAcl(w, roots);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            List<String> orgCodes = orgNameSupport.codesOfName(kw);
            w.and(q -> {
                q.like(AiKnowledgeChunk::getTitle, kw)
                        .or().like(AiKnowledgeChunk::getContent, kw)
                        .or().like(AiKnowledgeChunk::getAclTags, kw);
                for (String code : orgCodes) {
                    q.or().like(AiKnowledgeChunk::getAclTags, code);
                }
            });
        }
        w.orderByDesc(AiKnowledgeChunk::getUpdatedAt);
        Page<AiKnowledgeChunk> result = chunkMapper.selectPage(p, w);
        List<AiResponses.ChunkVO> rows = result.getRecords().stream().map(c ->
                AiResponses.ChunkVO.builder()
                        .id(String.valueOf(c.getId()))
                        .sourceKey(c.getSourceKey())
                        .sourceId(c.getSourceId())
                        .title(c.getTitle())
                        .location(c.getLocation())
                        .aclTags(orgNameSupport.display(c.getAclTags()))
                        .chars(c.getChars() == null ? "0" : String.valueOf(c.getChars()))
                        .updated(c.getUpdatedAt() == null ? "" : c.getUpdatedAt().format(DateTimeFormatter.ofPattern("MM-dd HH:mm")))
                        .build()).collect(Collectors.toList());
        return AiResponses.PageResult.<AiResponses.ChunkVO>builder()
                .records(rows).total(result.getTotal()).page(result.getCurrent()).size(result.getSize()).build();
    }

    private SyncResult syncWiki(AiSourceConfig cfg) {
        String cursor = cursorOf(cfg);
        int added = 0;
        String nextCursor = cursor;
        int size = batchSize();
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            SyncCursor c = parseSyncCursor(cursor);
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT id, title, content, visibility, specified_orgs, org_code, updated_at "
                            + "FROM polaris_wiki.wiki_article WHERE deleted=0 AND status='PUBLISHED' "
                            + "AND " + afterClause(c) + " ORDER BY updated_at ASC, id ASC LIMIT ?",
                    afterArgs(c, size));
            if (rows.isEmpty()) {
                break;
            }
            int batchAdded = 0;
            for (Map<String, Object> row : rows) {
                String content = textSupport.clean(str(row, "content"));
                if (content.isEmpty()) {
                    continue;
                }
                String sourceId = str(row, "id");
                String rawVisibility = str(row, "visibility").toUpperCase(java.util.Locale.ROOT);
                String visibility = switch (rawVisibility) {
                    case "PUBLIC", "SPECIFIED" -> rawVisibility;
                    default -> "ORG";
                };
                String specified = str(row, "specified_orgs");
                String org = str(row, "org_code");
                String acl = "PUBLIC".equals(visibility) ? "全员可见"
                        : ("SPECIFIED".equals(visibility) && !specified.isEmpty()
                                ? "指定组织：" + specified : "组织：" + org);
                batchAdded += replaceChunks("wiki", sourceId, str(row, "title"), content,
                        visibility, org, specified, acl, timeOf(row, "updated_at"));
                cursor = timeOf(row, "updated_at").format(TIME_FMT) + "|" + sourceId;
            }
            added += batchAdded;
            nextCursor = cursor;
            if (rows.size() < size) {
                break;
            }
        }
        return new SyncResult(added, 0, nextCursor);
    }

    private SyncResult syncCms(AiSourceConfig cfg) {
        String cursor = cursorOf(cfg);
        int added = 0;
        String nextCursor = cursor;
        int size = batchSize();
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            SyncCursor c = parseSyncCursor(cursor);
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT id, title, content, org_code, updated_at FROM cms.cms_article "
                            + "WHERE deleted=0 AND status=3 AND " + afterClause(c)
                            + " ORDER BY updated_at ASC, id ASC LIMIT ?",
                    afterArgs(c, size));
            if (rows.isEmpty()) {
                break;
            }
            int batchAdded = 0;
            for (Map<String, Object> row : rows) {
                String content = textSupport.clean(str(row, "content"));
                if (content.isEmpty()) {
                    continue;
                }
                String sourceId = str(row, "id");
                String org = str(row, "org_code");
                batchAdded += replaceChunks("cms", sourceId, str(row, "title"), content,
                        "PUBLIC", org, "", "全员可见", timeOf(row, "updated_at"));
                cursor = timeOf(row, "updated_at").format(TIME_FMT) + "|" + sourceId;
            }
            added += batchAdded;
            nextCursor = cursor;
            if (rows.size() < size) {
                break;
            }
        }
        return new SyncResult(added, 0, nextCursor);
    }

    private SyncResult syncPolicy(AiSourceConfig cfg) {
        String cursor = cursorOf(cfg);
        LocalDateTime after = parseCursor(cursor);
        List<AiPolicyDocument> docs = policyMapper.selectList(new LambdaQueryWrapper<AiPolicyDocument>()
                .gt(AiPolicyDocument::getUpdatedAt, after)
                .orderByAsc(AiPolicyDocument::getUpdatedAt)
                .last("LIMIT " + batchSize()));
        int added = 0;
        String nextCursor = cursor;
        for (AiPolicyDocument doc : docs) {
            String visibility = "ORG".equalsIgnoreCase(doc.getVisibility()) ? "ORG" : "PUBLIC";
            String acl = "PUBLIC".equals(visibility) ? "全员可见"
                    : (StringUtils.hasText(doc.getSpecifiedOrgs()) ? "指定组织：" + doc.getSpecifiedOrgs() : "组织：" + doc.getOrgCode());
            added += replaceChunks("policy", doc.getDocNo(), doc.getTitle(), doc.getContent(),
                    visibility, doc.getOrgCode(), doc.getSpecifiedOrgs(), acl, doc.getUpdatedAt());
            if (doc.getUpdatedAt() != null) {
                nextCursor = doc.getUpdatedAt().format(TIME_FMT);
            }
        }
        return new SyncResult(added, 0, nextCursor);
    }

    /** 业务库只读摘要：只导 information_schema 表注释与口径，不导任何人员明细。 */
    private SyncResult syncSummary(AiSourceConfig cfg) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT TABLE_SCHEMA, TABLE_NAME, TABLE_COMMENT FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA IN ('polaris_ehr','polaris_finance','polaris_contract','polaris_asset') "
                        + "AND TABLE_COMMENT IS NOT NULL AND TABLE_COMMENT <> '' "
                        + "AND TABLE_NAME NOT LIKE 'bak_%' ORDER BY TABLE_SCHEMA, TABLE_NAME LIMIT 200");
        LocalDateTime now = LocalDateTime.now();
        String cursor = now.format(TIME_FMT);
        int added = 0;
        for (Map<String, Object> row : rows) {
            String schema = str(row, "TABLE_SCHEMA");
            String table = str(row, "TABLE_NAME");
            String comment = str(row, "TABLE_COMMENT");
            String sourceId = schema + "." + table;
            String content = "业务库只读摘要：" + schema + "." + table + "，口径说明：" + comment
                    + "。仅导字段口径与统计规则，不导人员明细；使用时以各业务服务实时计算结果为准。";
            added += replaceChunks("summary", sourceId, table + "（" + schema + "）", content,
                    "PUBLIC", "", "", "全员可见", now);
        }
        return new SyncResult(added, 0, cursor);
    }

    private int replaceChunks(String sourceKey, String sourceId, String title, String content,
                              String visibility, String orgCode, String specifiedOrgs, String aclTags,
                              LocalDateTime sourceUpdatedAt) {
        // 物理删除而非逻辑删除：唯一键含 deleted，逻辑删除留下的 tombstone 会让下次替换撞 uk_ai_chunk_src
        chunkMapper.deletePhysicalBySource(sourceKey, sourceId);
        List<String> parts = textSupport.split(content, CHUNK_CHARS);
        int added = 0;
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            AiKnowledgeChunk chunk = new AiKnowledgeChunk();
            chunk.setSourceKey(sourceKey);
            chunk.setSourceId(sourceId);
            chunk.setTitle(title == null ? "" : title);
            chunk.setLocation(parts.size() > 1 ? "第 " + (i + 1) + " 段" : "全文");
            chunk.setContent(part);
            chunk.setAclTags(aclTags);
            chunk.setVisibility(visibility);
            chunk.setAclOrgCode(orgCode == null ? "" : orgCode);
            chunk.setSpecifiedOrgs(specifiedOrgs == null ? "" : specifiedOrgs);
            chunk.setChars(part.length());
            chunk.setSourceUpdatedAt(sourceUpdatedAt);
            chunk.setOrgCode(orgCode == null ? "" : orgCode);
            chunkMapper.insert(chunk);
            added++;
        }
        return added;
    }

    private int batchSize() {
        return Math.max(10, Math.min(1000, batchSize));
    }

    private String cursorOf(AiSourceConfig cfg) {
        return StringUtils.hasText(cfg.getLastCursor()) ? cfg.getLastCursor() : DEFAULT_CURSOR;
    }

    private LocalDateTime parseCursor(String cursor) {
        SyncCursor c = parseSyncCursor(cursor);
        return c.time();
    }

    /** 兼容旧纯时间游标与新「时间|id」复合游标，避免相同时间戳文章被跳过。 */
    private SyncCursor parseSyncCursor(String cursor) {
        if (!StringUtils.hasText(cursor)) {
            return new SyncCursor(LocalDateTime.of(2020, 1, 1, 0, 0), "");
        }
        int bar = cursor.indexOf('|');
        String timePart = (bar >= 0 ? cursor.substring(0, bar) : cursor).trim();
        String idPart = bar >= 0 ? cursor.substring(bar + 1).trim() : "";
        try {
            return new SyncCursor(LocalDateTime.parse(timePart, TIME_FMT), idPart);
        } catch (Exception ignored) {
            try {
                return new SyncCursor(LocalDateTime.parse(timePart, DateTimeFormatter.ISO_LOCAL_DATE_TIME), idPart);
            } catch (Exception e) {
                return new SyncCursor(LocalDateTime.of(2020, 1, 1, 0, 0), "");
            }
        }
    }

    private String afterClause(SyncCursor c) {
        return c.id().isEmpty()
                ? "updated_at > ?"
                : "(updated_at > ? OR (updated_at = ? AND id > ?))";
    }

    private Object[] afterArgs(SyncCursor c, int size) {
        return c.id().isEmpty()
                ? new Object[]{c.time(), size}
                : new Object[]{c.time(), c.time(), c.id(), size};
    }

    private LocalDateTime timeOf(Map<String, Object> row, String key) {
        Object val = row.get(key);
        if (val instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (val instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return LocalDateTime.now();
    }

    private String str(Map<String, Object> row, String key) {
        Object val = row.get(key);
        return val == null ? "" : String.valueOf(val).trim();
    }

    private String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private record SyncResult(int added, int removed, String cursor) {
    }

    private record SyncCursor(LocalDateTime time, String id) {
    }
}
