package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** AI 可配置单据模板。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_doc_template")
public class AiDocTemplate extends BaseEntity {

    private String tplKey;
    private String label;
    private String app;
    private String formSystem;
    private String formRoute;
    private String formTitle;
    private String submitMethod;
    private String submitUrl;
    private String submitBodyTemplate;
    private String target;
    private String keywords;
    private String fieldsSchema;
    private String checks;
    /** 可选字段自动补全配置（JSON），由业务库只读数据回填草稿，如会议室空闲匹配 */
    private String lookupConfig;
    private Boolean enabled;
    private String orgCode;
}
