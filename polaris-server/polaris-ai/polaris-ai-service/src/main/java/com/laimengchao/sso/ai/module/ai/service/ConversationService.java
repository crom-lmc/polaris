package com.laimengchao.sso.ai.module.ai.service;

import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;

import java.util.List;

/** AI 助手会话持久化：按当前账号隔离，支持新对话、历史会话切换与删除。 */
public interface ConversationService {

    List<AiResponses.ConversationVO> list();

    AiResponses.ConversationDetailVO detail(String id);

    AiResponses.ConversationDetailVO create(AiRequests.ConversationSave req);

    AiResponses.ConversationDetailVO update(String id, AiRequests.ConversationSave req);

    void delete(String id);
}
