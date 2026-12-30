package com.laimengchao.sso.ai.module.ai.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** AI 助手请求体集合。 */
public final class AiRequests {

    private AiRequests() {
    }

    @Data
    public static class ToggleRequest {
        private Boolean enabled;
    }

    @Data
    public static class ModelSave {
        private String modelKey;
        private String name;
        private String provider;
        private String protocol;
        private String modelId;
        private String baseUrl;
        private String keyEnv;
        private Boolean isDefault;
        private Integer priority;
        private String scenes;
        private BigDecimal temperature;
        private Integer maxInputTokens;
        private Integer timeoutMs;
        private Integer concurrency;
        private BigDecimal inputPrice;
        private BigDecimal outputPrice;
        private Boolean enabled;
    }

    @Data
    public static class ModelTest {
        private String modelKey;
    }

    @Data
    public static class TemplateSave {
        private String tplKey;
        private String label;
        private String app;
        private String formSystem;
        private String formRoute;
        private String formTitle;
        private String submitMethod;
        private String submitUrl;
        private String submitBodyTemplate;
        private String target;
        private List<String> keywords;
        private List<FieldDef> fieldsSchema;
        private List<String> checks;
        private Boolean enabled;
    }

    @Data
    public static class RecordSourceSave {
        private String tplKey;
        private String name;
        private String keywords;
        private String tableName;
        private String noField;
        private String searchFields;
        private String displayFields;
        private String ownerField;
        private String ownerMode;
        private String orgField;
        private String aclMode;
        private String detailUrl;
        private String valueLabels;
        private String dateField;
        private String dateScope;
        private Integer limitSize;
        private Boolean enabled;
    }

    @Data
    public static class FieldDef {
        private String label;
        /** 与原业务表单一致的控件类型：date / daterange / time / select / number / textarea / text */
        private String type;
        /** 原业务表单对应的字段名，用于跳转后回填 */
        private String fieldKey;
        /** 下拉静态选项 */
        private List<String> options;
        /** 动态选项来源（可选）：dict:xxx / employees / departments / rooms，留空则用 options */
        private String optionsSource;
        /** 用户未明确给出该字段时的默认值（与原业务表单默认一致，如 time 的 09:00 / 18:00） */
        private String defaultValue;
        /** 输出用：解析后的展示名与业务值映射，不落库 */
        private List<AiResponses.OptionItemVO> optionItems;
        private Boolean required;
        private String note;
    }

    @Data
    public static class ChatRequest {
        private String question;
        private String modelKey;
        private String scene;
        /** 当前会话 ID：用于问答时带最近 2~3 轮历史，支持「再详细点」等追问；为空则单轮。 */
        private String conversationId;
    }

    @Data
    public static class ConversationSave {
        private String title;
        private List<Object> messages;
    }
}
