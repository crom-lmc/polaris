package com.laimengchao.sso.wiki.module.wiki.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** wiki 返回对象集合：雪花 ID / 外键一律 String，避免前端精度丢失。 */
public final class WikiVOs {

    private WikiVOs() {}

    @Data
    public static class ArticleVO {
        private String id;
        private String no;
        private String title;
        private String authorId;
        private String summary;
        private String content;
        private String contentType;
        private String category;
        private String templateName;
        private List<String> tags = new ArrayList<>();
        private String visibility;
        private List<String> specifiedOrgs = new ArrayList<>();
        private String orgCode;
        private String spaceName;
        private String authorName;
        private String status;
        private String dirId;
        private Integer viewCount;
        private Integer likeCount;
        private Integer favoriteCount;
        private Integer version;
        private Boolean top;
        private String updatedAt;
        private String publishedAt;
        private List<AttachmentVO> attachments = new ArrayList<>();
    }

    @Data
    public static class AttachmentVO {
        private String fileId;
        private String name;
        private String url;
    }

    /** 知识下载：URL 为文件服务 DOWNLOAD 签名直链；PDF 的 content 为 base64 字节。 */
    @Data
    public static class DownloadVO {
        private String type;
        private String fileName;
        private String url;
        private String content;
    }

    @Data
    public static class DirVO {
        private String id;
        private String parentId;
        private String name;
        private String creatorName;
        private Boolean mine;
    }

    @Data
    public static class TemplateVO {
        private String id;
        private String name;
        private String category;
        private String bodyTemplate;
        private String bodyFormat;
        private Integer usedCount;
        private Boolean enabled;
        private String ownerName;
        private String description;
        private String updatedAt;
    }

    @Data
    public static class ApprovalInfoVO {
        private String instanceId;
        private String bizType;
        private String bizNo;
        private String title;
        private Integer status;
        private String statusName;
        private String applicantName;
        private String createdAt;
        private String finishedAt;
    }

    @Data
    public static class ProfileVO {
        private String accountId;
        private String username;
        /** EHR 员工姓名；账号名缺失时前端展示用 */
        private String displayName;
        /** EHR 员工所属组织名称；审批节点按部门负责人解析时使用 */
        private String deptName;
        private String orgCode;
        private String scopeCode;
    }

    @Data
    public static class TopicVO {
        private String id;
        private String no;
        private String name;
        private String description;
        private String ownerName;
        private String spaceName;
        private Integer articleCount;
        private String updatedAt;
        /** 详情时才带：专题文章（含标题/编号/分类）。 */
        private List<TopicArticleVO> articles = new ArrayList<>();
    }

    @Data
    public static class TopicArticleVO {
        private String id;
        private String no;
        private String title;
        private String category;
        private Integer sort;
    }

    @Data
    public static class CommentVO {
        private String id;
        private String articleId;
        private String authorName;
        private String content;
        private Integer likes;
        private String status;
        private String createdAt;
    }

    @Data
    public static class VersionVO {
        private String id;
        private String articleId;
        private Integer version;
        private String content;
        private String summary;
        private String templateName;
        private String editorName;
        private String changeNote;
        private String source;
        private String createdAt;
    }

    @Data
    public static class FavoriteVO {
        private String id;
        private String no;
        private String title;
        private String category;
        private String spaceName;
        private String authorName;
        private String visibility;
        private String updatedAt;
        /** favorite / like / published */
        private String kind;
    }

    @Data
    public static class StatCardVO {
        private String label;
        private long value;
        private String foot;
    }

    /** 统计报表一次取回全部数据，避免同一批知识被重复查询。 */
    @Data
    public static class DashboardVO {
        private List<StatCardVO> stats = new ArrayList<>();
        private List<Map<String, Object>> trend = new ArrayList<>();
        private List<Map<String, Object>> categories = new ArrayList<>();
        private List<Map<String, Object>> spaces = new ArrayList<>();
        private List<Map<String, Object>> contributors = new ArrayList<>();
    }

    /** 概览页一次取回统计卡、热门与最近更新。 */
    @Data
    public static class OverviewVO {
        private List<StatCardVO> stats = new ArrayList<>();
        private List<ArticleVO> hot = new ArrayList<>();
        private List<ArticleVO> recent = new ArrayList<>();
    }
}
