package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 制度文件解析结果（供 policy 知识源切片同步）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_policy_document")
public class AiPolicyDocument extends BaseEntity {

    private String docNo;
    private String title;
    private String location;
    private String content;
    private String fileIds;
    private String visibility;
    private String specifiedOrgs;
    private String orgCode;
}
