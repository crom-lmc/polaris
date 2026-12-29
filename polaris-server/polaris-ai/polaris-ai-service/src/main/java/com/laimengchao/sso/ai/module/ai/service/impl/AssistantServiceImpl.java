package com.laimengchao.sso.ai.module.ai.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.common.AiErrorCode;
import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiDocTemplate;
import com.laimengchao.sso.ai.module.ai.entity.AiKnowledgeChunk;
import com.laimengchao.sso.ai.module.ai.entity.AiModelConfig;
import com.laimengchao.sso.ai.module.ai.entity.AiUsageLog;
import com.laimengchao.sso.ai.module.ai.service.AssistantService;
import com.laimengchao.sso.ai.module.ai.service.ConversationService;
import com.laimengchao.sso.ai.module.ai.service.DocTemplateService;
import com.laimengchao.sso.ai.module.ai.service.DocumentService;
import com.laimengchao.sso.ai.module.ai.service.DraftRecordService;
import com.laimengchao.sso.ai.module.ai.service.KnowledgeRetrievalService;
import com.laimengchao.sso.ai.module.ai.service.ModelConfigService;
import com.laimengchao.sso.ai.module.ai.service.UsageLogService;
import com.laimengchao.sso.ai.module.ai.support.AclSupport;
import com.laimengchao.sso.ai.module.ai.support.AiProviderSupport;
import com.laimengchao.sso.ai.module.ai.support.BusinessRecordLookupSupport;
import com.laimengchao.sso.ai.module.ai.support.DraftLookupSupport;
import com.laimengchao.sso.ai.module.ai.support.JsonSupport;
import com.laimengchao.sso.ai.module.ai.support.OptionLookupSupport;
import com.laimengchao.sso.ai.module.ai.support.OrgNameSupport;
import com.laimengchao.sso.ai.module.ai.support.TextSupport;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * 员工侧助手实现：只生成问答文本与单据草稿 JSON，不写业务库、不自动提交、不绕过审批。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssistantServiceImpl implements AssistantService {

    private static final Pattern PHONE = Pattern.compile("1[3-9]\\d{9}");
    private static final Pattern ID_CARD = Pattern.compile("\\d{17}[\\dXx]");
    /** 指代型追问前缀：沿用上一轮主题补全检索词，避免「那…」脱离上下文召回无关资料 */
    private static final Pattern FOLLOW_UP = Pattern.compile("^(那|那么|它|这个|该|还有|另外|再|接着|上面|刚才|其中|具体)");
    /** 单次模型调用超时上限：空内容自动重试一次后仍留足精简上下文补救与故障转移预算。 */
    private static final int CALL_TIMEOUT_MS = 20000;
    /** 文档类提问词：命中具体文档时直接按原格式展示原文，不由模型改写摘要 */
    private static final Set<String> DOC_NOUNS = Set.of(
            "报告", "月报", "周报", "季报", "年报", "述职", "纪要", "制度",
            "方案", "总结", "规范", "流程", "手册", "说明", "指引", "公告", "通知", "模板", "清单");

    private final ModelConfigService modelConfigService;
    private final ConversationService conversationService;
    private final KnowledgeRetrievalService retrievalService;
    private final DocTemplateService docTemplateService;
    private final DocumentService documentService;
    private final DraftRecordService draftRecordService;
    private final UsageLogService usageLogService;
    private final AiProviderSupport providerSupport;
    private final DraftLookupSupport draftLookupSupport;
    private final OptionLookupSupport optionLookupSupport;
    private final BusinessRecordLookupSupport businessRecordLookupSupport;
    private final AclSupport aclSupport;
    private final JsonSupport jsonSupport;
    private final OrgNameSupport orgNameSupport;
    private final TextSupport textSupport;
    private final ObjectMapper objectMapper;

    @Value("${ai.enabled:true}")
    private boolean aiEnabled;

    @Override
    public AiResponses.ChatVO chat(AiRequests.ChatRequest req) {
        return chat(req, null);
    }

    @Override
    public AiResponses.ChatVO chat(AiRequests.ChatRequest req, Consumer<String> onDelta) {
        if (!aiEnabled) {
            throw new BizException(AiErrorCode.AI_DISABLED);
        }
        String question = req == null || req.getQuestion() == null ? "" : req.getQuestion().trim();
        if (question.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "提问内容不能为空");
        }
        String accountId = accountIdOf(AccountContext.getAccountId());
        String username = AccountContext.getUsername() == null ? "" : AccountContext.getUsername();
        String orgCode = "";

        // 限流：按账号 20 次/分钟、200 次/日
        if (usageLogService.rateLimited(accountId)) {
            record(accountId, username, orgCode, "", question, "", "限流", 0, 0, BigDecimal.ZERO);
            throw new BizException(AiErrorCode.RATE_LIMITED);
        }
        if (usageLogService.budgetExceeded()) {
            record(accountId, username, orgCode, "", question, "", "失败", 0, 0, BigDecimal.ZERO);
            throw new BizException(AiErrorCode.BUDGET_EXCEEDED);
        }

        // 简单问候/闲聊直接友好回应，不检索知识库、不消耗模型额度
        if (isGreeting(question)) {
            record(accountId, username, orgCode, "", question, "", "问候", 0, 0, BigDecimal.ZERO);
            return AiResponses.ChatVO.builder()
                    .answer("你好，我是北极星 AI 助手。可以问我制度、报告、知识库内容，检索你有权限的单据并跳转原系统查看详情，也可以直接说「帮我请 12 月 26 到 28 日 3 天年假」生成单据草稿；只检索你有权限的内容。")
                    .modelKey(req == null ? null : req.getModelKey())
                    .state("问候")
                    .citations(List.of())
                    .tokens(0)
                    .cost(BigDecimal.ZERO)
                    .build();
        }

        // 业务单据检索：按配置接入业务库，SQL 层硬过滤数据权限；命中无权限单号直接拒绝，不泄露任何字段
        Optional<BusinessRecordLookupSupport.Result> recordResult = businessRecordLookupSupport.search(
                question, accountId, username, aclSupport.currentRoots());
        if (recordResult.isPresent()) {
            BusinessRecordLookupSupport.Result r = recordResult.get();
            if (r.denied()) {
                record(accountId, username, orgCode, "", question, "", "无权限命中", 0, 0, BigDecimal.ZERO);
                return AiResponses.ChatVO.builder()
                        .answer("您没有权限访问该单据！")
                        .modelKey("")
                        .state("无权限命中")
                        .citations(List.of())
                        .tokens(0)
                        .cost(BigDecimal.ZERO)
                        .build();
            }
            String answer = r.records().isEmpty()
                    ? "未检索到你有权限查看的《" + r.sourceName() + "》。"
                    : "已找到 " + r.records().size() + " 条你有权限查看的《" + r.sourceName()
                    + "》，点卡片上的「去原系统查看详情」可跳转核对：";
            record(accountId, username, orgCode, "", question, "", "单据检索", 0, 0, BigDecimal.ZERO);
            return AiResponses.ChatVO.builder()
                    .answer(answer)
                    .modelKey("")
                    .state("单据检索")
                    .citations(List.of())
                    .records(r.records())
                    .tokens(0)
                    .cost(BigDecimal.ZERO)
                    .build();
        }

        Optional<AiDocTemplate> matchedTpl = docTemplateService.match(question);
        // wiki 文档权限提示：明确指向某篇 wiki 文档却无数据权限时直接返回固定提示，
        // 不召回内容、不调用模型、不泄露文档标题与组织编码
        if (matchedTpl.isEmpty() && retrievalService.deniedWikiDocument(question)) {
            record(accountId, username, orgCode, "", question, "", "无权限命中", 0, 0, BigDecimal.ZERO);
            return AiResponses.ChatVO.builder()
                    .answer("您没有权限访问该文档！")
                    .modelKey("")
                    .state("无权限命中")
                    .citations(List.of())
                    .tokens(0)
                    .cost(BigDecimal.ZERO)
                    .build();
        }
        String scene = matchedTpl.isPresent() ? "填单" : "问答";
        List<AiModelConfig> chain = modelConfigService.failoverChain(
                req == null ? null : req.getModelKey(), scene);
        if (chain.isEmpty()) {
            record(accountId, username, orgCode, "", question, "", "失败", 0, 0, BigDecimal.ZERO);
            throw new BizException(AiErrorCode.NO_AVAILABLE_MODEL);
        }

        // 填单场景只需要字段抽取，不检索知识库，也不返回与草稿无关的引用；
        // 指代型追问（「那…」「再详细点」）补入上一轮问题做检索，避免脱离上下文召回无关制度
        String searchQuery = matchedTpl.isPresent()
                ? question
                : followUpQuery(question, req == null ? null : req.getConversationId());
        List<AiKnowledgeChunk> hits = matchedTpl.isPresent()
                ? List.of()
                : dedupeByDocument(retrievalService.search(searchQuery, 5));
        // 命中具体文档时，直接返回源系统原文（按原格式渲染），不交给模型改写摘要
        AiResponses.DocumentVO directDoc = matchedTpl.isEmpty() ? matchPrimaryDocument(question, hits) : null;
        if (directDoc != null) {
            List<AiResponses.Citation> docCitations = new ArrayList<>();
            for (AiKnowledgeChunk c : hits) {
                docCitations.add(citationOf(c));
            }
            String sources = docCitations.stream().map(AiResponses.Citation::getTitle).limit(5)
                    .collect(java.util.stream.Collectors.joining(","));
            record(accountId, username, orgCode, usedModelOf(chain), question, sources,
                    "原文直达", 0, 0, BigDecimal.ZERO);
            return AiResponses.ChatVO.builder()
                    .answer("已找到《" + directDoc.getTitle() + "》原文，按原文件格式展示如下；如需查看源系统文件，点「打开源文件」。")
                    .modelKey(usedModelOf(chain))
                    .state("原文直达")
                    .citations(docCitations)
                    .document(directDoc)
                    .tokens(0)
                    .cost(BigDecimal.ZERO)
                    .build();
        }
        String systemPrompt = matchedTpl.isPresent()
                ? draftSystemPrompt(matchedTpl.get())
                : qaSystemPrompt(hits, contextChunks(question), contextChars(question));
        // 填单只输出 JSON，不把历史消息当成字段来源；问答场景带最近几轮，支持「再详细点」等追问
        String history = matchedTpl.isEmpty() && req != null ? recentHistory(req.getConversationId()) : "";
        String userPrompt = matchedTpl.isPresent()
                ? "请按字段 Schema 从下面的自然语言描述中抽取草稿值，仅输出 JSON 对象：\n" + resolveRelativeDates(question)
                : (history.isEmpty() ? "" : history + "\n\n")
                        + "用户问题：" + question
                        + (hits.isEmpty() ? "" : "\n涉及上述资料的内容请结合资料作答，并用 [1][2] 标注引用来源；与资料无关的通用问题正常作答，无需引用。");
        // 草稿抽取与原文直达不流式推送（JSON 不应逐字展示），只有模型问答正文增量下发
        Consumer<String> emit = onDelta != null && matchedTpl.isEmpty() && directDoc == null ? onDelta : null;

        RuntimeException lastError = null;
        boolean sawEmptyContent = false;
        AiProviderSupport.Completion completion = null;
        AiModelConfig used = null;
        long deadline = System.currentTimeMillis() + 50_000;
        for (AiModelConfig model : chain) {
            if (System.currentTimeMillis() >= deadline) {
                log.warn("模型故障转移预算耗尽，停止尝试后续模型");
                break;
            }
            try {
                completion = emit == null
                        ? providerSupport.call(model, systemPrompt, userPrompt, true, CALL_TIMEOUT_MS)
                        : providerSupport.stream(model, systemPrompt, userPrompt, emit, CALL_TIMEOUT_MS);
                if (emit != null && isTruncated(completion.content())) {
                    log.warn("流式输出为空或半句截断，转精简上下文补救：model={}", model.getModelKey());
                    sawEmptyContent = true;
                    completion = null;
                    break;
                }
                used = model;
                break;
            } catch (BizException e) {
                lastError = e;
                if (e.getMessage() != null && e.getMessage().contains("返回空内容")) {
                    sawEmptyContent = true;
                    // 空内容已重试过，备用模型若不可用只会拖到网关超时，直接兜底
                    break;
                }
                // 401/403 不切换备用模型（Key 无效属于配置问题）
                if (AiErrorCode.MODEL_KEY_MISSING.getCode() == e.getCode()) {
                    break;
                }
                log.warn("模型故障转移：{} -> {}", model.getModelKey(), e.getMessage());
            }
        }
        if (completion == null && sawEmptyContent && matchedTpl.isEmpty() && !hits.isEmpty()
                && System.currentTimeMillis() < deadline) {
            // 空内容偶发：用前 2 条切片、每条 280 字做一次超短上下文补救，避免用户看到空白兜底
            try {
                completion = providerSupport.call(chain.get(0),
                        qaSystemPrompt(hits, 2, 280), userPrompt, false, 12000);
                used = chain.get(0);
                if (emit != null && completion.content() != null && !completion.content().isEmpty()) {
                    emit.accept(completion.content());
                }
                log.info("空内容后精简上下文补救成功：model={}", used.getModelKey());
            } catch (BizException e) {
                log.warn("空内容后精简上下文补救失败：{}", e.getMessage());
            }
        }
        if (completion == null) {
            // 任一模型返回空内容且最终无有效回答时给友好提示，避免前端出现空白气泡或 504；其他错误仍按异常处理
            if (sawEmptyContent) {
                List<AiResponses.Citation> fallbackCitations = hits.stream()
                        .map(this::citationOf).toList();
                String sources = fallbackCitations.stream().map(AiResponses.Citation::getTitle)
                        .limit(5).collect(java.util.stream.Collectors.joining(","));
                record(accountId, username, orgCode, chain.get(0).getModelKey(), question, sources, "空回答兜底", 0, 0, BigDecimal.ZERO);
                StringBuilder fallback = new StringBuilder();
                if (hits.isEmpty()) {
                    fallback.append("抱歉，暂时没有生成回复，请换个说法重试。");
                } else {
                    fallback.append("模型暂未生成完整总结，以下为检索到的可见资料要点：\n\n");
                    for (int i = 0; i < Math.min(3, hits.size()); i++) {
                        AiKnowledgeChunk c = hits.get(i);
                        String snippet = textSupport.clean(c.getContent());
                        if (snippet.length() > 160) {
                            snippet = snippet.substring(0, 160) + "…";
                        }
                        fallback.append("[").append(i + 1).append("] ").append(c.getTitle())
                                .append("（").append(orgNameSupport.display(c.getAclTags())).append("）\n")
                                .append(snippet).append("\n\n");
                    }
                    fallback.append("可点击引用查看原文，或换个说法重试。");
                }
                if (emit != null) {
                    emit.accept(fallback.toString());
                }
                return AiResponses.ChatVO.builder()
                        .answer(fallback.toString())
                        .modelKey(chain.get(0).getModelKey())
                        .state("空回答兜底")
                        .citations(fallbackCitations)
                        .tokens(0)
                        .cost(BigDecimal.ZERO)
                        .build();
            }
            record(accountId, username, orgCode, chain.get(0).getModelKey(), question, "", "失败", 0, 0, BigDecimal.ZERO);
            throw lastError == null ? new BizException(AiErrorCode.MODEL_CALL_FAILED) : lastError;
        }

        String state = "成功";
        if (hits.isEmpty() && matchedTpl.isEmpty() && retrievalService.hasAnyChunks()) {
            state = "无相关命中";
        }
        List<AiResponses.Citation> citations = new ArrayList<>();
        for (AiKnowledgeChunk c : hits) {
            citations.add(citationOf(c));
        }
        String sources = citations.stream().map(c -> c.getTitle()).limit(5)
                .collect(java.util.stream.Collectors.joining(","));

        AiResponses.DraftCardVO draft = null;
        String answer = completion.content();
        if (matchedTpl.isPresent()) {
            draft = buildDraft(matchedTpl.get(), completion.content(), question);
            draft.setRecordId(draftRecordService.save(draft, question, used.getModelKey()));
            answer = "已按「" + matchedTpl.get().getLabel() + "」生成草稿，请核对后带入原表单自行提交；"
                    + "日期、天数、金额与审批均由原业务服务复核。";
        }
        record(accountId, username, orgCode, used.getModelKey(), question, sources, state,
                completion.inputTokens(), completion.outputTokens(), completion.cost());
        return AiResponses.ChatVO.builder()
                .answer(answer)
                .modelKey(used.getModelKey())
                .state(state)
                .citations(citations)
                .draft(draft)
                .tokens(completion.inputTokens() + completion.outputTokens())
                .cost(completion.cost())
                .build();
    }

    private static boolean isGreeting(String q) {
        String s = q.replaceAll("[\\s!！。.,，?？~～、]", "").toLowerCase();
        return s.matches("(hi|hello|hey|你好|您好|嗨|在吗|在么|早上好|中午好|下午好|晚上好|谢谢|多谢|thanks|thankyou)+");
    }

    /** 长上下文是 hy4-flash 空回答与超时的主因：首次请求即按问题长度收敛召回段数与单段字数。 */
    private static int contextChunks(String question) {
        return question.length() > 80 ? 2 : 3;
    }

    private static int contextChars(String question) {
        if (question.length() > 80) {
            return 320;
        }
        return question.length() > 30 ? 400 : 450;
    }

    private String qaSystemPrompt(List<AiKnowledgeChunk> hits, int maxChunks, int maxChars) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是北极星企业内部 AI 助手，同时具备通用问答能力。\n");
        if (hits.isEmpty()) {
            sb.append("当前没有检索到与问题相关的可见企业知识资料。可以正常回答问候、常识、写作、翻译、计算、编程等通用问题，"
                    + "简洁清晰、不强行引用；若问题明显涉及公司内部制度、业务数据、单据或具体文档，"
                    + "请如实说明未检索到可见的企业资料，不要编造公司内部信息。\n\n");
        } else {
            sb.append("涉及公司制度、业务流程、单据、组织人员、报告等企业内容时，仅依据以下已授权资料回答，"
                    + "资料不足时如实说明，不得编造，每条企业资料结论用 [序号] 标注引用来源；"
                    + "与资料无关的通用问题（如常识、写作、计算、编程）正常作答，无需标注引用。\n\n");
        }
        int limit = Math.min(hits.size(), Math.max(1, maxChunks));
        for (int i = 0; i < limit; i++) {
            AiKnowledgeChunk c = hits.get(i);
            String content = c.getContent() == null ? "" : c.getContent();
            if (content.length() > maxChars) {
                content = content.substring(0, maxChars);
            }
            sb.append("[").append(i + 1).append("] ")
                    .append(c.getTitle()).append("（").append(c.getLocation()).append("，")
                    .append(orgNameSupport.display(c.getAclTags())).append("）\n").append(content).append("\n\n");
        }
        return sb.toString();
    }

    /** 与调用侧保持一致的截断判定：空内容或极短且无句末标点的半句输出视为无效。 */
    private static boolean isTruncated(String content) {
        if (content == null || content.isBlank()) {
            return true;
        }
        String s = content.trim();
        return s.length() < 100 && !s.matches("(?s).*[。！？.!?}\\]]$");
    }

    /** 同一文档的多个切片只保留首条（检索结果已按相关性降序），避免引用列表重复同一标题。 */
    private static List<AiKnowledgeChunk> dedupeByDocument(List<AiKnowledgeChunk> hits) {
        Set<String> seen = new java.util.HashSet<>();
        List<AiKnowledgeChunk> out = new ArrayList<>();
        for (AiKnowledgeChunk c : hits) {
            String key = (c.getSourceKey() == null ? "" : c.getSourceKey()) + "|"
                    + (c.getSourceId() == null ? "" : c.getSourceId());
            if (seen.add(key)) {
                out.add(c);
            }
        }
        return out;
    }

    /** 指代型追问补入上一轮用户问题，让检索也继承上下文；新话题或首轮提问保持原句。 */
    private String followUpQuery(String question, String conversationId) {
        if (conversationId == null || conversationId.isBlank() || question.length() > 30
                || !FOLLOW_UP.matcher(question).find()) {
            return question;
        }
        String last = lastUserQuestion(conversationId);
        if (last.isEmpty() || last.equals(question)) {
            return question;
        }
        return (last.length() > 60 ? last.substring(0, 60) : last) + " " + question;
    }

    /** 取会话中最近一条用户问题，仅用于追问检索词改写；越权或异常静默忽略。 */
    private String lastUserQuestion(String conversationId) {
        try {
            List<Object> msgs = conversationService.detail(conversationId).getMessages();
            if (msgs == null || msgs.isEmpty()) {
                return "";
            }
            for (int i = msgs.size() - 1; i >= 0; i--) {
                if (!(msgs.get(i) instanceof Map<?, ?> m)) {
                    continue;
                }
                if (!"user".equals(String.valueOf(m.get("role") == null ? "" : m.get("role")))) {
                    continue;
                }
                return String.valueOf(m.get("content") == null ? "" : m.get("content")).trim();
            }
        } catch (Exception e) {
            log.debug("追问检索词改写跳过：conversationId={} err={}", conversationId, e.getMessage());
        }
        return "";
    }

    /** 取当前账号会话最近 3 轮（最多 6 条）作为追问上下文；会话不存在或越权时静默忽略。 */
    private String recentHistory(String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            return "";
        }
        try {
            List<Object> msgs = conversationService.detail(conversationId).getMessages();
            if (msgs == null || msgs.isEmpty()) {
                return "";
            }
            int from = Math.max(0, msgs.size() - 6);
            StringBuilder sb = new StringBuilder("最近对话记录（仅用于理解追问，回答仍以当前问题与已授权资料为准）：\n");
            for (int i = from; i < msgs.size(); i++) {
                if (!(msgs.get(i) instanceof Map<?, ?> m)) {
                    continue;
                }
                String role = String.valueOf(m.get("role") == null ? "" : m.get("role"));
                if (!"user".equals(role) && !"assistant".equals(role)) {
                    continue;
                }
                String content = String.valueOf(m.get("content") == null ? "" : m.get("content")).trim();
                if (content.isEmpty()) {
                    continue;
                }
                if (content.length() > 280) {
                    content = content.substring(0, 280) + "…";
                }
                sb.append("user".equals(role) ? "用户：" : "助手：").append(content).append("\n");
            }
            return sb.length() > "最近对话记录（仅用于理解追问，回答仍以当前问题与已授权资料为准）：\n".length()
                    ? sb.toString() : "";
        } catch (Exception e) {
            log.debug("多轮上下文读取跳过：conversationId={} err={}", conversationId, e.getMessage());
            return "";
        }
    }

    /** 文档类提问且标题与问题高度吻合时，直接定位源系统原文。 */
    private AiResponses.DocumentVO matchPrimaryDocument(String question, List<AiKnowledgeChunk> hits) {
        if (hits.isEmpty() || question.length() > 80) {
            return null;
        }
        boolean asksDoc = DOC_NOUNS.stream().anyMatch(question::contains);
        if (!asksDoc) {
            return null;
        }
        Set<String> qWords = textSupport.keywords(question);
        Map<String, AiKnowledgeChunk> docs = new LinkedHashMap<>();
        for (AiKnowledgeChunk c : hits) {
            if (c.getSourceKey() == null || c.getSourceId() == null) continue;
            docs.putIfAbsent(c.getSourceKey() + "|" + c.getSourceId(), c);
        }
        AiKnowledgeChunk best = null;
        int bestScore = 0;
        for (AiKnowledgeChunk c : docs.values()) {
            // 问题中明确给出年份/月份时，原文标题必须一致，避免同名不同期文档错配
            if (!samePeriod(question, c.getTitle())) {
                continue;
            }
            int titleScore = textSupport.score(qWords, c.getTitle(), "");
            if (titleScore > bestScore) {
                bestScore = titleScore;
                best = c;
            }
        }
        // 6 个以上标题关键词命中，认为是明确指向该文档
        if (best == null || bestScore < 18) {
            return null;
        }
        return documentService.findOriginal(best.getSourceKey(), best.getSourceId());
    }

    /** 问题中出现年份或「X月」时，候选标题必须包含相同年份与月份，防止跨期文档错配。 */
    private static boolean samePeriod(String question, String title) {
        String t = title == null ? "" : title;
        java.util.regex.Matcher y = java.util.regex.Pattern.compile("(19|20)\\d{2}").matcher(question);
        while (y.find()) {
            if (!t.contains(y.group())) {
                return false;
            }
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,2})月").matcher(question);
        while (m.find()) {
            String month = Integer.parseInt(m.group(1)) + "月";
            if (!t.contains(month)) {
                return false;
            }
        }
        return true;
    }

    private AiResponses.Citation citationOf(AiKnowledgeChunk c) {
        return AiResponses.Citation.builder()
                .sourceKey(c.getSourceKey())
                .sourceId(c.getSourceId())
                .title(c.getTitle())
                .location(c.getLocation())
                .aclTags(orgNameSupport.display(c.getAclTags()))
                .sourceUrl(sourceUrlOf(c.getSourceKey(), c.getSourceId()))
                .build();
    }

    private String sourceUrlOf(String sourceKey, String sourceId) {
        if (sourceKey == null || sourceId == null) return "";
        if ("wiki".equals(sourceKey)) {
            return "https://polaris-wiki.laimengchao.site/browse?openId=" + sourceId;
        }
        if ("cms".equals(sourceKey)) {
            return "https://polaris-cms.laimengchao.site/articles/" + sourceId + "/edit";
        }
        return "";
    }

    private String usedModelOf(List<AiModelConfig> chain) {
        return chain.isEmpty() ? "" : chain.get(0).getModelKey();
    }

    private String draftSystemPrompt(AiDocTemplate tpl) {
        return "你是北极星单据草稿抽取器。只依据用户的自然语言描述抽取字段值，"
                + "仅输出一个 JSON 对象，key 为字段中文名，value 为字符串；不要输出解释、Markdown 或代码块。\n"
                + "严格按字段 type 输出原业务表单格式：date 用 YYYY-MM-DD（相对日期如“昨天/明天”按当前日期换算），"
                + "daterange 用“YYYY-MM-DD ~ YYYY-MM-DD”，time 用 HH:mm（如“18点-22点”拆成开始时间 18:00、结束时间 22:00），"
                + "datetime 用 YYYY-MM-DDTHH:mm:ss（如“12月24日9点”按当前年份换算为 2026-12-24T09:00:00），"
                + "number 仅输出纯数字，textarea 输出简明事由。\n"
                + "select 字段必须从 options 中选择精确展示名（人员输出姓名、部门输出部门全称、字典输出中文名），不要输出编码或ID。\n"
                + "能从上下文确定的字段必须填写，尤其“上午/下午/晚上/中午”等相对时段默认指今天，必须输出日期；"
                + "字段配置了 defaultValue 时，用户未明确给出该字段值则直接采用 defaultValue，不要留空；"
                + "确实无法确定的字段才输出空字符串，附件类字段输出“待上传（fileIds）”。\n"
                + "目标模板：" + tpl.getLabel() + "（" + tpl.getFormTitle() + "）\n"
                + "字段 Schema：" + optionLookupSupport.promptSchema(tpl) + "\n"
                + "护栏：" + tpl.getChecks() + "\n";
    }

    private AiResponses.DraftCardVO buildDraft(AiDocTemplate tpl, String content, String question) {
        Map<String, Object> values = new LinkedHashMap<>();
        try {
            String raw = content.trim();
            int start = raw.indexOf('{');
            int end = raw.lastIndexOf('}');
            if (start >= 0 && end > start) {
                values = objectMapper.readValue(raw.substring(start, end + 1), Map.class);
            }
        } catch (Exception e) {
            log.warn("草稿 JSON 解析失败，返回空字段草稿：{}", e.getMessage());
        }
        draftLookupSupport.apply(tpl, values, question);
        List<AiRequests.FieldDef> defs = jsonSupport.readFields(tpl.getFieldsSchema());
        List<AiResponses.DraftFieldVO> fields = new ArrayList<>();
        for (AiRequests.FieldDef def : defs) {
            Object v = values.get(def.getLabel());
            String value = v == null ? "" : String.valueOf(v).trim();
            List<AiResponses.OptionItemVO> items = "select".equals(def.getType())
                    ? optionLookupSupport.resolve(def) : Collections.emptyList();
            List<String> labels = items.stream().map(AiResponses.OptionItemVO::getLabel).toList();
            String normalized = normalizeDraftValue(def, value, items);
            // 用户未给出（或模型留空/输出非法下拉值）时，使用模板配置与原业务表单一致的默认值
            if (normalized.isEmpty() && def.getDefaultValue() != null && !def.getDefaultValue().isBlank()) {
                normalized = normalizeDraftValue(def, def.getDefaultValue().trim(), items);
            }
            fields.add(AiResponses.DraftFieldVO.builder()
                    .label(def.getLabel())
                    .type(def.getType() == null || def.getType().isBlank() ? "text" : def.getType())
                    .fieldKey(def.getFieldKey())
                    .options(labels.isEmpty() ? def.getOptions() : labels)
                    .optionsSource(def.getOptionsSource())
                    .optionItems(items)
                    .value(normalized)
                    .required(Boolean.TRUE.equals(def.getRequired()))
                    .note(def.getNote())
                    .build());
        }
        return AiResponses.DraftCardVO.builder()
                .key(tpl.getTplKey())
                .label(tpl.getLabel())
                .formTitle(tpl.getFormTitle())
                .formSystem(tpl.getFormSystem())
                .formRoute(tpl.getFormRoute())
                .target(tpl.getTarget())
                .fields(fields)
                .checks(jsonSupport.readStrings(tpl.getChecks()))
                .build();
    }

    /** 在调用模型前把「昨天/明天」等相对日期替换为绝对日期，避免模型自行臆算。 */
    private String resolveRelativeDates(String text) {
        java.time.LocalDate today = java.time.LocalDate.now();
        java.time.LocalDate monday = today.minusDays(today.getDayOfWeek().getValue() - 1L);
        String s = text;
        // 先把「本周X / 下周X / 下下周X」换算成绝对日期，避免模型把「下周五」算错月份
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(下下周|下周|本周|这周)([一二三四五六日天])").matcher(s);
        StringBuffer buf = new StringBuffer();
        while (m.find()) {
            int weekOffset = "下下周".equals(m.group(1)) ? 2 : "下周".equals(m.group(1)) ? 1 : 0;
            String wd = m.group(2);
            int dayOfWeek = "日".equals(wd) || "天".equals(wd) ? 7 : "一二三四五六".indexOf(wd) + 1;
            String abs = monday.plusDays(weekOffset * 7L + dayOfWeek - 1L).toString();
            m.appendReplacement(buf, java.util.regex.Matcher.quoteReplacement(abs));
        }
        m.appendTail(buf);
        s = buf.toString();
        // 「下个月X号 / 下月X号 / 本月X号」
        m = java.util.regex.Pattern.compile("(下个月|下月|本月|这个月)(\\d{1,2})[日号]").matcher(s);
        buf = new StringBuffer();
        while (m.find()) {
            java.time.LocalDate base = "下个月".equals(m.group(1)) || "下月".equals(m.group(1))
                    ? today.plusMonths(1).withDayOfMonth(1) : today.withDayOfMonth(1);
            int day = Math.min(base.lengthOfMonth(), Integer.parseInt(m.group(2)));
            String abs = base.withDayOfMonth(day).toString();
            m.appendReplacement(buf, java.util.regex.Matcher.quoteReplacement(abs));
        }
        m.appendTail(buf);
        s = buf.toString();
        s = s.replace("前天", today.minusDays(2).toString())
                .replace("昨天", today.minusDays(1).toString())
                .replace("今天", today.toString())
                .replace("明天", today.plusDays(1).toString())
                .replace("后天", today.plusDays(2).toString());
        // 「下午14点-16点」等只有时段词、未给具体日期时默认指今天
        boolean hasDate = Pattern.compile("\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}月\\d{1,2}[日号]?|本周|这周|下周|下下周|"
                + today.toString() + "|" + today.plusDays(1) + "|" + today.minusDays(1)).matcher(s).find();
        if (!hasDate && Pattern.compile("上午|下午|晚上|中午|今晚|今早|傍晚").matcher(s).find()) {
            s = "日期" + today.toString() + "，" + s;
        }
        return s;
    }

    /** 把模型口语化日期/时间归一化为原业务表单控件要求的值。 */
    private String normalizeDraftValue(AiRequests.FieldDef def, String raw, List<AiResponses.OptionItemVO> items) {
        if (raw == null || raw.isEmpty() || "null".equalsIgnoreCase(raw)) return "";
        String type = def.getType() == null ? "" : def.getType();
        if ("select".equals(type)) {
            return optionLookupSupport.match(raw, items.isEmpty() ? staticItems(def.getOptions()) : items);
        }
        switch (type) {
            case "date":
                return normalizeDate(raw);
            case "daterange":
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("(\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}月\\d{1,2}[日号]?)").matcher(raw);
                List<String> dates = new ArrayList<>();
                while (m.find()) dates.add(normalizeDate(m.group()));
                if (dates.size() >= 2) return dates.get(0) + " ~ " + dates.get(1);
                if (dates.size() == 1) return dates.get(0) + " ~ " + dates.get(0);
                return raw;
            case "time":
                java.util.regex.Matcher tm = java.util.regex.Pattern
                        .compile("(\\d{1,2})\\s*[:：点]\\s*(\\d{1,2})?").matcher(raw);
                if (tm.find()) {
                    return String.format("%02d:%02d",
                            Math.min(23, Integer.parseInt(tm.group(1))),
                            tm.group(2) == null || tm.group(2).isEmpty() ? 0 : Math.min(59, Integer.parseInt(tm.group(2))));
                }
                return raw;
            case "datetime":
                java.util.regex.Matcher dm = java.util.regex.Pattern
                        .compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})(?:[T\\s]+(\\d{1,2})(?:\\s*[:：点]\\s*(\\d{1,2}))?)?")
                        .matcher(raw);
                if (dm.find()) {
                    String day = String.format("%04d-%02d-%02d", Integer.parseInt(dm.group(1)),
                            Integer.parseInt(dm.group(2)), Integer.parseInt(dm.group(3)));
                    int hh = dm.group(4) == null ? 9 : Math.min(23, Integer.parseInt(dm.group(4)));
                    int mm = dm.group(5) == null || dm.group(5).isEmpty() ? 0 : Math.min(59, Integer.parseInt(dm.group(5)));
                    return day + "T" + String.format("%02d:%02d:00", hh, mm);
                }
                return raw;
            case "number":
                String num = raw.replaceAll("[^0-9.]", "");
                return num.isEmpty() ? "" : num;
            default:
                return raw;
        }
    }

    private static List<AiResponses.OptionItemVO> staticItems(List<String> options) {
        List<AiResponses.OptionItemVO> out = new ArrayList<>();
        if (options != null) {
            for (String o : options) {
                if (o != null && !o.isBlank()) {
                    out.add(AiResponses.OptionItemVO.builder().label(o.trim()).value(o.trim()).build());
                }
            }
        }
        return out;
    }

    private String normalizeDate(String raw) {
        String s = raw.trim();
        java.time.LocalDate today = java.time.LocalDate.now();
        if (s.contains("昨天")) return today.minusDays(1).toString();
        if (s.contains("前天")) return today.minusDays(2).toString();
        if (s.contains("明天")) return today.plusDays(1).toString();
        if (s.contains("后天")) return today.plusDays(2).toString();
        if (s.contains("今天")) return today.toString();
        java.util.regex.Matcher full = java.util.regex.Pattern
                .compile("(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})").matcher(s);
        if (full.find()) {
            return String.format("%04d-%02d-%02d", Integer.parseInt(full.group(1)),
                    Integer.parseInt(full.group(2)), Integer.parseInt(full.group(3)));
        }
        java.util.regex.Matcher md = java.util.regex.Pattern
                .compile("(\\d{1,2})月(\\d{1,2})").matcher(s);
        if (md.find()) {
            return String.format("%04d-%02d-%02d", today.getYear(),
                    Integer.parseInt(md.group(1)), Integer.parseInt(md.group(2)));
        }
        return s;
    }

    private void record(String accountId, String username, String orgCode, String modelKey,
                        String question, String sources, String state,
                        int inputTokens, int outputTokens, BigDecimal cost) {
        AiUsageLog logRow = new AiUsageLog();
        logRow.setAccountId(accountId);
        logRow.setUsername(username);
        logRow.setOrgCode(orgCode);
        logRow.setModelKey(modelKey);
        logRow.setQuestion(mask(question.length() > 200 ? question.substring(0, 200) : question));
        logRow.setSources(sources.length() > 250 ? sources.substring(0, 250) : sources);
        logRow.setInputTokens(inputTokens);
        logRow.setOutputTokens(outputTokens);
        logRow.setCost(cost);
        logRow.setState(state);
        usageLogService.record(logRow);
    }

    private String mask(String text) {
        // 先脱敏 18 位身份证，避免其中子串被手机号规则抢先命中导致脱敏不全
        String s = ID_CARD.matcher(text).replaceAll("******************");
        return PHONE.matcher(s).replaceAll("1**********");
    }

    private String accountIdOf(Long id) {
        return id == null ? "" : String.valueOf(id);
    }
}
