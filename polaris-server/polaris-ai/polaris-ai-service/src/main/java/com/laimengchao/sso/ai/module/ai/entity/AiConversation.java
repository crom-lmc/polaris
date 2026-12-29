package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** AI 助手会话记录：按账号保存对话消息，支持新对话与历史会话切换。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_conversation")
public class AiConversation extends BaseEntity {

    private String accountId;
    private String username;
    private String title;
    private String messagesJson;
    private Integer messageCount;
}
