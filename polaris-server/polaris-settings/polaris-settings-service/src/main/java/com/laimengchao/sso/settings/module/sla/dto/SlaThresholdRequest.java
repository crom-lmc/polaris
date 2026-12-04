package com.laimengchao.sso.settings.module.sla.dto;

import lombok.Data;

/** 管理端 SLA 阈值新增/编辑请求。 */
@Data
public class SlaThresholdRequest {

    private String scope;
    private String targetCode;
    private String targetName;
    private Integer slaHours;
    private Integer enabled;
    private Integer sort;
}
