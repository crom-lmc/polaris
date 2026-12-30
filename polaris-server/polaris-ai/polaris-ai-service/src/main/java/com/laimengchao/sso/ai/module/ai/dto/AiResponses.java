package com.laimengchao.sso.ai.module.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** AI 助手响应体集合；所有雪花 ID 以 String 下发，防前端精度丢失。 */
public final class AiResponses {

    private AiResponses() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PageResult<T> {
        private List<T> records;
        private long total;
        private long page;
        private long size;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ModelVO {
        private String id;
        private String modelKey;
        private String name;
        private String provider;
        private String protocol;
        private String modelId;
        private String baseUrl;
        private String keyEnv;
        private String keyState;
        private Boolean keyConfigured;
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
        private String health;
        private String lastCheckAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SourceVO {
        private String id;
        private String sourceKey;
        private String name;
        private String origin;
        private String freq;
        private String cron;
        private Integer chunkCount;
        private String lastSyncAt;
        private Boolean enabled;
        private String state;
        private String note;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChunkVO {
        private String id;
        private String sourceKey;
        private String sourceId;
        private String title;
        private String location;
        private String aclTags;
        private String chars;
        private String updated;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TemplateVO {
        private String id;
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
        private List<AiRequests.FieldDef> fieldsSchema;
        private List<String> checks;
        private Boolean enabled;
        private String updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UsageVO {
        private String id;
        private String account;
        private String org;
        private String model;
        private String question;
        private String sources;
        private Integer tokens;
        private BigDecimal cost;
        private String state;
        private String time;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OverviewVO {
        private Integer totalChunks;
        private Integer sourcesEnabled;
        private Integer sourcesTotal;
        private Integer monthQuestions;
        private Integer noPermissionCount;
        private BigDecimal monthCost;
        private Integer syncFailed;
        private String lastSyncAt;
        private Integer modelEnabled;
        private Integer modelTotal;
        private List<ModelVO> models;
        private Boolean aiEnabled;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Citation {
        private String sourceKey;
        private String sourceId;
        private String title;
        private String location;
        private String aclTags;
        /** 源系统原文链接，空表示不可回跳（如业务库摘要） */
        private String sourceUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocumentVO {
        private String sourceKey;
        private String sourceId;
        private String title;
        private String location;
        private String aclTags;
        /** RICH_TEXT / MARKDOWN / TEXT */
        private String contentType;
        /** 原始文件内容（保留原排版标签） */
        private String content;
        private String sourceUrl;
        /** 文档元信息，如述职人、部门、年度、模板名 */
        private List<String> meta;
        /** 源系统附件 ID 列表 */
        private List<String> fileIds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BusinessRecordVO {
        private String id;
        private String tplKey;
        /** 单据类型名称，如「费用报销单」 */
        private String sourceName;
        private String title;
        private String no;
        /** 有序展示字段（已做枚举翻译） */
        private List<LabelValue> fields;
        /** 原系统详情链接，空表示不可回跳 */
        private String detailUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LabelValue {
        private String label;
        private String value;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RecordSourceVO {
        private String id;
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
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DraftFieldVO {
        private String label;
        private String type;
        private String fieldKey;
        private List<String> options;
        private String optionsSource;
        /** 下拉选项的展示名与业务值映射（如「差旅费」→ TRAVEL、「王明」→ employeeId） */
        private List<OptionItemVO> optionItems;
        private String value;
        private Boolean required;
        private String note;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OptionItemVO {
        private String label;
        private String value;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DraftCardVO {
        private String key;
        private String label;
        private String formTitle;
        private String formSystem;
        private String formRoute;
        private String target;
        private List<DraftFieldVO> fields;
        private List<String> checks;
        /** 草稿落库记录ID，用于回传「已带入原表单」状态 */
        private String recordId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DraftRecordVO {
        private String id;
        private String account;
        private String label;
        private String formTitle;
        private String formSystem;
        private String question;
        private List<DraftFieldVO> fields;
        private String summary;
        private String modelKey;
        private String state;
        private String time;
        private String gotoAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatVO {
        private String answer;
        private String modelKey;
        private String state;
        private List<Citation> citations;
        private DraftCardVO draft;
        /** 命中具体文档时返回原文件全文，按原格式展示 */
        private DocumentVO document;
        /** 业务单据检索结果（已按数据权限硬过滤） */
        private List<BusinessRecordVO> records;
        private Integer tokens;
        private BigDecimal cost;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConversationVO {
        private String id;
        private String title;
        private Integer messageCount;
        private String updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConversationDetailVO {
        private String id;
        private String title;
        private List<Object> messages;
        private String updatedAt;
    }
}
