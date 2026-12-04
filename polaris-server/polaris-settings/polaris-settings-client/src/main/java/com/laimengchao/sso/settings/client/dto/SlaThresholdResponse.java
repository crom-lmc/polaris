package com.laimengchao.sso.settings.client.dto;

import lombok.Data;

/** SLA 阈值配置（配置中心下发的最小结构）。 */
@Data
public class SlaThresholdResponse {

    /** GLOBAL / CATEGORY / ITEM */
    private String scope;
    /** GLOBAL 为空；CATEGORY 为 IT/AD/HR；ITEM 为事项编码如 IT-04 */
    private String targetCode;
    private String targetName;
    /** 阈值小时 */
    private Integer slaHours;
}
