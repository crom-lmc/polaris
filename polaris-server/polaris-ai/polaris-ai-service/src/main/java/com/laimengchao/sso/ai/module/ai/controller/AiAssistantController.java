package com.laimengchao.sso.ai.module.ai.controller;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.service.AssistantService;
import com.laimengchao.sso.ai.module.ai.service.ConversationService;
import com.laimengchao.sso.ai.module.ai.service.DocTemplateService;
import com.laimengchao.sso.ai.module.ai.service.DocumentService;
import com.laimengchao.sso.ai.module.ai.service.DraftRecordService;
import com.laimengchao.sso.ai.module.ai.service.ModelConfigService;
import com.laimengchao.sso.common.R;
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
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;

/**
 * 员工侧悬浮助手接口：所有已登录用户可用（不要求 ai 应用权限码），
 * 问答与单据草稿在同一对话流完成，不写业务库、不自动提交。
 */
@RestController
@RequestMapping("/api/ai/assistant")
@RequiredArgsConstructor
public class AiAssistantController {

    private final AssistantService assistantService;
    private final ConversationService conversationService;
    private final DocTemplateService docTemplateService;
    private final ModelConfigService modelConfigService;
    private final DocumentService documentService;
    private final DraftRecordService draftRecordService;

    @PostMapping("/chat")
    public R<AiResponses.ChatVO> chat(@RequestBody AiRequests.ChatRequest req) {
        return R.ok(assistantService.chat(req));
    }

    /** 流式问答：delta 逐段推送正文，done 下发完整 ChatVO（含引用/草稿/单据卡片），error 下发错误文本。 */
    @PostMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public SseEmitter chatStream(@RequestBody AiRequests.ChatRequest req) {
        SseEmitter emitter = new SseEmitter(60_000L);
        try {
            AiResponses.ChatVO vo = assistantService.chat(req, delta -> {
                try {
                    emitter.send(SseEmitter.event().name("delta").data(delta, org.springframework.http.MediaType.TEXT_PLAIN));
                } catch (IOException e) {
                    throw new IllegalStateException("流式输出中断", e);
                }
            });
            emitter.send(SseEmitter.event().name("done").data(vo));
            emitter.complete();
        } catch (Exception e) {
            try {
                emitter.send(SseEmitter.event().name("error").data(
                        e instanceof com.laimengchao.sso.common.BizException ? e.getMessage() : "请求失败，请稍后重试",
                        org.springframework.http.MediaType.TEXT_PLAIN));
                emitter.complete();
            } catch (Exception ignored) {
                // 客户端已断开，无需重复发送
            }
        }
        return emitter;
    }

    /** 按引用定位源系统原文（保留原排版），越权或无原文时返回 null。 */
    @GetMapping("/document")
    public R<AiResponses.DocumentVO> document(@RequestParam String sourceKey, @RequestParam String sourceId) {
        return R.ok(documentService.findOriginal(sourceKey, sourceId));
    }

    /** 仅下发已启用模板，供悬浮助手即时识别单据类型。 */
    @GetMapping("/templates")
    public R<List<AiResponses.TemplateVO>> activeTemplates() {
        List<AiResponses.TemplateVO> all = docTemplateService.list();
        return R.ok(all.stream().filter(t -> Boolean.TRUE.equals(t.getEnabled())).toList());
    }

    /** 仅下发已启用且已配置 Token 的模型，Key 信息不回显。 */
    @GetMapping("/models")
    public R<List<AiResponses.ModelVO>> models() {
        return R.ok(modelConfigService.list().stream()
                .filter(m -> Boolean.TRUE.equals(m.getEnabled()) && Boolean.TRUE.equals(m.getKeyConfigured()))
                .map(m -> AiResponses.ModelVO.builder()
                        .modelKey(m.getModelKey())
                        .name(m.getName())
                        .provider(m.getProvider())
                        .isDefault(m.getIsDefault())
                        .health(m.getHealth())
                        .build())
                .toList());
    }

    /** 当前账号的历史会话列表（倒序，最多 50 条）。 */
    @GetMapping("/conversations")
    public R<List<AiResponses.ConversationVO>> conversations() {
        return R.ok(conversationService.list());
    }

    /** 查看指定会话的完整消息。 */
    @GetMapping("/conversations/{id}")
    public R<AiResponses.ConversationDetailVO> conversation(@PathVariable String id) {
        return R.ok(conversationService.detail(id));
    }

    /** 新建会话（首条问答完成后再创建，避免空会话堆积）。 */
    @PostMapping("/conversations")
    public R<AiResponses.ConversationDetailVO> createConversation(
            @RequestBody(required = false) AiRequests.ConversationSave req) {
        return R.ok(conversationService.create(req));
    }

    /** 保存/更新会话消息。 */
    @PutMapping("/conversations/{id}")
    public R<AiResponses.ConversationDetailVO> updateConversation(
            @PathVariable String id, @RequestBody(required = false) AiRequests.ConversationSave req) {
        return R.ok(conversationService.update(id, req));
    }

    /** 删除会话（逻辑删除，仅本人可操作）。 */
    @DeleteMapping("/conversations/{id}")
    public R<Void> deleteConversation(@PathVariable String id) {
        conversationService.delete(id);
        return R.ok();
    }

    /** 当前账号生成的单据草稿留存记录（最近 50 条）。 */
    @GetMapping("/drafts")
    public R<List<AiResponses.DraftRecordVO>> drafts() {
        return R.ok(draftRecordService.mine());
    }

    /** 用户点击「去原表单核对」后标记已带入（仅本人可操作）。 */
    @PostMapping("/drafts/{id}/goto")
    public R<Void> markDraftGoto(@PathVariable String id) {
        draftRecordService.markGoto(id);
        return R.ok();
    }

    /** 通用核对表单提交业务接口成功后回写状态（仅本人可操作）。 */
    @PostMapping("/drafts/{id}/submitted")
    public R<Void> markDraftSubmitted(@PathVariable String id) {
        draftRecordService.markSubmitted(id);
        return R.ok();
    }
}
