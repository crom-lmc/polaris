package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 知识收藏：article_id + account_id 唯一（逻辑删除列参与唯一键，可重复收藏）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_favorite")
public class WikiFavorite extends BaseEntity {

    private Long articleId;
    private Long accountId;
    private String orgCode;
}
