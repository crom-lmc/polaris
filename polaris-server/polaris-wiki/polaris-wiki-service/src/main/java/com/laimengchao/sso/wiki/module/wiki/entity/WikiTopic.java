package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 专题专辑：维护人即创建人，文章关联单独存 wiki_topic_article。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_topic")
public class WikiTopic extends BaseEntity {

    private String no;
    private String name;
    private String description;
    private String ownerName;
    private String orgCode;
    private Integer articleCount;
}
