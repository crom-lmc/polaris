package com.laimengchao.sso.wiki.module.wiki.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 公开知识自建目录：不按组织过滤，org_code 仅作预留与审计。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wiki_dir")
public class WikiDir extends BaseEntity {

    private Long parentId;
    private String name;
    private String creatorId;
    private String creatorName;
    private String orgCode;
}
