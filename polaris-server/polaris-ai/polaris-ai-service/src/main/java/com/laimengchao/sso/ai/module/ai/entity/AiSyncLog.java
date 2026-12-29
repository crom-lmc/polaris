package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** AI 知识同步日志。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_sync_log")
public class AiSyncLog extends BaseEntity {

    private String sourceKey;
    private String triggerType;
    private String status;
    private Integer added;
    private Integer removed;
    private String message;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private String orgCode;
}
