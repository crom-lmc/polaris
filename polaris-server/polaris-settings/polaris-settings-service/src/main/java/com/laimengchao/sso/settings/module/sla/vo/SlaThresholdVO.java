package com.laimengchao.sso.settings.module.sla.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

/** 管理端 SLA 阈值配置响应。 */
@Data
public class SlaThresholdVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private String scope;
    private String targetCode;
    private String targetName;
    private Integer slaHours;
    private Integer enabled;
    private Integer builtIn;
    private Integer sort;
}
