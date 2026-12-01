package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 知识条目：公开/授权双轨，公共字段见 BaseEntity（含 org_code 由子类声明）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_article")
public class WikiArticle extends BaseEntity {

    private String no;
    private String title;
    private String summary;
    private String content;
    private String contentType;
    private String fileIds;
    private String category;
    /** 所选知识模板名称；模板正文已在 content 中，模板变更不回溯。 */
    private String templateName;
    private String tags;
    private String visibility;
    private String specifiedOrgs;
    private String orgCode;
    private String spaceName;
    private String ownerDept;
    private String authorId;
    private String authorName;
    private String status;
    private Long dirId;
    private Integer viewCount;
    private Integer likeCount;
    private Integer favoriteCount;
    private Integer version;
    private Integer topFlag;
    private java.time.LocalDateTime publishedAt;
}
