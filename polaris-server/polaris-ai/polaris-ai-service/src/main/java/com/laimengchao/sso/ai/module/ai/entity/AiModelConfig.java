package com.laimengchao.sso.ai.module.ai.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** AI 模型注册表（密钥只存环境变量名，不存明文）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_model_config")
public class AiModelConfig extends BaseEntity {

    private String modelKey;
    private String name;
    private String provider;
    private String protocol;
    private String modelId;
    private String baseUrl;
    private String keyEnv;
    private Boolean isDefault;
    private Integer priority;
    private String scenes;
    private BigDecimal temperature;
    private Integer maxInputTokens;
    private Integer timeoutMs;
    private Integer concurrency;
    private BigDecimal inputPrice;
    private BigDecimal outputPrice;
    private Boolean enabled;
    private String health;
    private LocalDateTime lastCheckAt;
    private String orgCode;
}
