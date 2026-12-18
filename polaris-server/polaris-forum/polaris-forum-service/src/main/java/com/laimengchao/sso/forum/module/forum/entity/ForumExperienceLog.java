package com.laimengchao.sso.forum.module.forum.entity;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

/** 论坛经验流水（只增，明细可追溯）。 */
@Data
public class ForumExperienceLog {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long accountId;
    /** POST/COMMENT/MIGRATE/MAKEUP */
    private String ruleKey;
    private Integer experience;
    @JsonSerialize(using = ToStringSerializer.class)
    private Long bizId;
    private String remark;
    private String createdAt;
}
