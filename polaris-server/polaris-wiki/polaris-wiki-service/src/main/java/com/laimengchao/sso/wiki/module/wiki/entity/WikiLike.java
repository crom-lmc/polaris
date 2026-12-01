package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 知识点赞：article_id + account_id 唯一（逻辑删除列参与唯一键，可重复点赞）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_like")
public class WikiLike extends BaseEntity {

    private Long articleId;
    private Long accountId;
    private String orgCode;
}
