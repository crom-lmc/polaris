package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/** AI 使用记录（提问脱敏，不记录回答全文）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_usage_log")
public class AiUsageLog extends BaseEntity {

    private String accountId;
    private String username;
    private String orgCode;
    private String modelKey;
    private String question;
    private String sources;
    private Integer inputTokens;
    private Integer outputTokens;
    private BigDecimal cost;
    private String state;
}
