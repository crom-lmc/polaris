package com.laimengchao.sso.contract.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 验收单选择项：合同域一次性组装验收单、合同往来单位与物料档案，
 * 供资产入库等下游弹窗按验收单选择并自动带出合同号/供应商/规格型号/单位。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AcceptanceOptionResponse {

    private String no;
    private String contractNo;
    private String supplierName;
    private String itemName;
    private String spec;
    private String unit;
    private BigDecimal qty;
    /** 本批验收到货金额 = 验收数量 × 合同清单单价，资产转固定资产原值的唯一来源 */
    private BigDecimal amount;
    private String date;
    private String categoryCode;
    private String categoryName;
    private boolean inboundEligible;
    private String inboundLabel;
}
