package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** AI 知识源配置与同步水位。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_source_config")
public class AiSourceConfig extends BaseEntity {

    private String sourceKey;
    private String name;
    private String origin;
    private String freq;
    private String cron;
    private Integer chunkCount;
    private LocalDateTime lastSyncAt;
    private String lastCursor;
    private Boolean enabled;
    private String state;
    private String note;
    private String orgCode;
}
