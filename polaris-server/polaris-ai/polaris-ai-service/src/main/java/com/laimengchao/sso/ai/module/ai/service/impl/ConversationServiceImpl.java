package com.laimengchao.sso.ai.module.ai.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.ai.module.ai.dto.AiRequests;
import com.laimengchao.sso.ai.module.ai.dto.AiResponses;
import com.laimengchao.sso.ai.module.ai.entity.AiConversation;
import com.laimengchao.sso.ai.module.ai.mapper.AiConversationMapper;
import com.laimengchao.sso.ai.module.ai.service.ConversationService;
import com.laimengchao.sso.ai.module.ai.support.OrgNameSupport;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 会话持久化实现：按账号隔离，限制单会话消息数与体积，防止误写他人会话。 */
@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private static final int MAX_CONVERSATIONS = 50;
    private static final int MAX_MESSAGES = 200;
    private static final int MAX_JSON_CHARS = 500_000;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private static final TypeReference<List<Object>> MESSAGE_LIST = new TypeReference<>() {
    };

    private final AiConversationMapper conversationMapper;
    private final ObjectMapper objectMapper;
    private final OrgNameSupport orgNameSupport;

    @Override
    public List<AiResponses.ConversationVO> list() {
        String accountId = accountIdOf();
        if (accountId == null) {
            return List.of();
        }
        List<AiConversation> rows = conversationMapper.selectList(new LambdaQueryWrapper<AiConversation>()
                .eq(AiConversation::getAccountId, accountId)
                .orderByDesc(AiConversation::getUpdatedAt)
                .last("LIMIT " + MAX_CONVERSATIONS));
        return rows.stream().map(c -> AiResponses.ConversationVO.builder()
                .id(String.valueOf(c.getId()))
                .title(c.getTitle())
                .messageCount(c.getMessageCount() == null ? 0 : c.getMessageCount())
                .updatedAt(c.getUpdatedAt() == null ? "" : c.getUpdatedAt().format(TIME_FMT))
                .build()).toList();
    }

    @Override
    public AiResponses.ConversationDetailVO detail(String id) {
        AiConversation c = owned(id);
        return AiResponses.ConversationDetailVO.builder()
                .id(String.valueOf(c.getId()))
                .title(c.getTitle())
                .messages(readMessages(c.getMessagesJson()))
                .updatedAt(c.getUpdatedAt() == null ? "" : c.getUpdatedAt().format(TIME_FMT))
                .build();
    }

    @Override
    public AiResponses.ConversationDetailVO create(AiRequests.ConversationSave req) {
        String accountId = accountIdOf();
        if (accountId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "未获取到登录账号");
        }
        String json = serialize(req == null ? List.of() : req.getMessages());
        AiConversation c = new AiConversation();
        c.setAccountId(accountId);
        c.setUsername(AccountContext.getUsername() == null ? "" : AccountContext.getUsername());
        List<Object> msgs = readMessages(json);
        c.setTitle(titleOf(req == null ? "" : req.getTitle(), msgs));
        c.setMessagesJson(json);
        c.setMessageCount(msgs.size());
        conversationMapper.insert(c);
        return AiResponses.ConversationDetailVO.builder()
                .id(String.valueOf(c.getId()))
                .title(c.getTitle())
                .messages(msgs)
                .updatedAt(c.getUpdatedAt() == null ? "" : c.getUpdatedAt().format(TIME_FMT))
                .build();
    }

    @Override
    public AiResponses.ConversationDetailVO update(String id, AiRequests.ConversationSave req) {
        AiConversation c = owned(id);
        String json = serialize(req == null ? List.of() : req.getMessages());
        List<Object> msgs = readMessages(json);
        c.setTitle(titleOf(req == null ? "" : req.getTitle(), msgs));
        c.setMessagesJson(json);
        c.setMessageCount(msgs.size());
        c.setUpdatedAt(LocalDateTime.now());
        conversationMapper.updateById(c);
        return AiResponses.ConversationDetailVO.builder()
                .id(String.valueOf(c.getId()))
                .title(c.getTitle())
                .messages(msgs)
                .updatedAt(c.getUpdatedAt() == null ? "" : c.getUpdatedAt().format(TIME_FMT))
                .build();
    }

    @Override
    public void delete(String id) {
        AiConversation c = owned(id);
        conversationMapper.deleteById(c.getId());
    }

    private AiConversation owned(String id) {
        String accountId = accountIdOf();
        if (id == null || id.isBlank() || accountId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "会话不存在");
        }
        long pk;
        try {
            pk = Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "会话不存在");
        }
        AiConversation c = conversationMapper.selectById(pk);
        if (c == null || !accountId.equals(c.getAccountId())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "会话不存在或无权限访问");
        }
        return c;
    }

    private static String accountIdOf() {
        Long id = AccountContext.getAccountId();
        return id == null ? null : String.valueOf(id);
    }

    private String serialize(List<Object> messages) {
        List<Object> safe = messages == null ? List.of()
                : (messages.size() > MAX_MESSAGES ? messages.subList(messages.size() - MAX_MESSAGES, messages.size()) : messages);
        try {
            String json = objectMapper.writeValueAsString(safe);
            if (json.length() > MAX_JSON_CHARS) {
                throw new BizException(ErrorCode.PARAM_ERROR, "会话内容过长，请开启新对话");
            }
            return json;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "会话内容格式错误");
        }
    }

    private List<Object> readMessages(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return displayAclTags(objectMapper.readValue(json, MESSAGE_LIST));
        } catch (Exception e) {
            return List.of();
        }
    }

    /** 历史会话中已保存的 aclTags 仍是组织编码，读取时统一转换为组织显示名称。 */
    @SuppressWarnings("unchecked")
    private List<Object> displayAclTags(List<Object> messages) {
        return (List<Object>) convertAclTags(messages);
    }

    private Object convertAclTags(Object node) {
        if (node instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((k, v) -> copy.put(String.valueOf(k),
                    "aclTags".equals(k) && v instanceof String s ? orgNameSupport.display(s) : convertAclTags(v)));
            return copy;
        }
        if (node instanceof List<?> list) {
            return list.stream().map(this::convertAclTags).toList();
        }
        return node;
    }

    private static String titleOf(String raw, List<Object> messages) {
        if (raw != null && !raw.isBlank()) {
            return raw.trim().length() > 60 ? raw.trim().substring(0, 60) : raw.trim();
        }
        for (Object item : messages) {
            if (!(item instanceof Map<?, ?> m)) {
                continue;
            }
            if (!"user".equals(String.valueOf(m.get("role")))) {
                continue;
            }
            String content = String.valueOf(m.get("content") == null ? "" : m.get("content")).trim();
            if (!content.isEmpty()) {
                return content.length() > 40 ? content.substring(0, 40) + "…" : content;
            }
        }
        return "新对话";
    }
}
