package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** AI 知识切片：入库时即绑定 ACL 权限标签，检索召回前硬过滤。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_knowledge_chunk")
public class AiKnowledgeChunk extends BaseEntity {

    private String sourceKey;
    private String sourceId;
    private String title;
    private String location;
    private String content;
    private String aclTags;
    private String visibility;
    private String aclOrgCode;
    private String specifiedOrgs;
    private Integer chars;
    private LocalDateTime sourceUpdatedAt;
    private String orgCode;
}
