package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 知识版本快照：发布/审批通过/手动保存时留痕。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_article_version")
public class WikiArticleVersion extends BaseEntity {

    private Long articleId;
    private Integer version;
    private String contentSnapshot;
    private String summarySnapshot;
    private String templateName;
    private String editorName;
    private String changeNote;
    private String source;
    private String orgCode;
}
