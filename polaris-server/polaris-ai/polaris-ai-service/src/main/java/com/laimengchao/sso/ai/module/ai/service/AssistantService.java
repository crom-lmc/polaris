package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;

/** 员工侧悬浮助手：同一对话流完成知识问答与单据草稿预填。 */
public interface AssistantService {

    AiResponses.ChatVO chat(AiRequests.ChatRequest req);
}
