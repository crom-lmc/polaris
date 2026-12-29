package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;

import java.util.function.Consumer;

/** 员工侧悬浮助手：同一对话流完成知识问答与单据草稿预填。 */
public interface AssistantService {

    AiResponses.ChatVO chat(AiRequests.ChatRequest req);

    /** 流式问答：onDelta 非空时逐段回调正文增量，返回完整结果供 SSE done 事件下发。 */
    AiResponses.ChatVO chat(AiRequests.ChatRequest req, Consumer<String> onDelta);
}
