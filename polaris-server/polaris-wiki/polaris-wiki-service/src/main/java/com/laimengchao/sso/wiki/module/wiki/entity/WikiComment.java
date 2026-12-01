package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 知识评论：status NORMAL/HIDDEN。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_comment")
public class WikiComment extends BaseEntity {

    private Long articleId;
    private String authorName;
    private String orgCode;
    private String content;
    private Integer likes;
    private String status;
}
