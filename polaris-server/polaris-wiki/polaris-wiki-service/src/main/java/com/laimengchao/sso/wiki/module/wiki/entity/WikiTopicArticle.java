package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 专题文章关联：sort 越小越靠前。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_topic_article")
public class WikiTopicArticle extends BaseEntity {

    private Long topicId;
    private Long articleId;
    private Integer sort;
    private String orgCode;
}
