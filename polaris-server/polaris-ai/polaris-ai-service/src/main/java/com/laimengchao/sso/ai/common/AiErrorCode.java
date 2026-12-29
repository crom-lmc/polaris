package com.laimengchao.sso.ai.common;

import com.laimengchao.sso.common.IErrorCode;
import lombok.Getter;

/** AI 助手业务码段（8901+，与 asset 8801+ / service 8701+ / wiki 8601+ 不冲突）。 */
@Getter
public enum AiErrorCode implements IErrorCode {

    MODEL_NOT_FOUND(8901, "模型配置不存在或已停用"),
    MODEL_KEY_MISSING(8902, "模型 API Key 未配置，无法发起调用"),
    MODEL_CALL_FAILED(8903, "模型调用失败，请稍后重试"),
    NO_AVAILABLE_MODEL(8904, "暂无可用模型，请检查模型配置与连通性"),
    RATE_LIMITED(8905, "提问过于频繁，请稍后再试"),
    BUDGET_EXCEEDED(8906, "本月 AI 预算已用尽，请联系管理员"),
    AI_DISABLED(8907, "AI 助手当前未启用"),
    SOURCE_NOT_FOUND(8908, "知识源不存在"),
    TEMPLATE_NOT_FOUND(8909, "单据模板不存在"),
    TEMPLATE_INVALID(8910, "单据模板配置不完整");

    private final int code;
    private final String message;

    AiErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
