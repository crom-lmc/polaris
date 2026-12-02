package com.laimengchao.sso.wiki.module.wiki.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** wiki 请求对象集合：单文件内聚，避免每个小 DTO 一个文件。 */
public final class WikiRequests {

    private WikiRequests() {}

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ArticleSaveRequest {
        private String title;
        private String summary;
        private String content;
        private String contentType;
        private List<String> fileIds = new ArrayList<>();
        private String category;
        private List<String> tags = new ArrayList<>();
        /** PUBLIC / ORG / SPECIFIED */
        private String visibility;
        private Long dirId;
        private String orgCode;
        private String spaceName;
        private List<String> specifiedOrgs = new ArrayList<>();
        private String templateName;
        private Integer topFlag;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DirSaveRequest {
        private Long parentId;
        private String name;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TemplateSaveRequest {
        private String name;
        private String category;
        private String bodyTemplate;
        /** RICH_TEXT / MARKDOWN，默认 RICH_TEXT。 */
        private String bodyFormat;
        private Boolean enabled;
        private String description;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class UploadBodyRequest {
        private String originalName;
        private String contentType;
        private String content;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TopicSaveRequest {
        private String name;
        private String description;
        /** 专题文章 id 列表（String 避免雪花精度丢失），顺序即排序。 */
        private List<String> articleIds = new ArrayList<>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CommentSaveRequest {
        private String content;
    }

    /** 审批中心终审回调；字段契约由 wiki 自己守护，不复用 settings 内部类。 */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ApprovalCallbackRequest {
        private String instanceId;
        private String bizType;
        private String bizId;
        private String bizNo;
        private Integer result;
        private Boolean approved;
        private Long applicantId;
        private String applicantName;
        private String templateCode;
        private Map<String, Object> formData = new LinkedHashMap<>();
        private String finishedAt;
    }
}
