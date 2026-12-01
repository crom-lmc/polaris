package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 知识模板：正文模板在新建知识时直接载入编辑器，模板变更不回溯已发布知识。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_template")
public class WikiTemplate extends BaseEntity {

    private String name;
    private String category;
    /** 正文模板：新建知识选此模板时直接载入编辑器。 */
    private String bodyTemplate;
    /** 正文模板格式：RICH_TEXT（HTML）/ MARKDOWN，默认 RICH_TEXT 兼容存量手写 HTML 模板。 */
    private String bodyFormat;
    private Integer usedCount;
    private Integer enabled;
    private String ownerName;
    private String description;
    private String orgCode;
}
