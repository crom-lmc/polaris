package com.laimengchao.sso.finance.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/** 付款单响应（供跨服回写单号）。 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentResponse {

    private String no;
    private String contractNo;
    private String party;
    private BigDecimal amount;
    /** PENDING / PAID / CANCELLED */
    private String status;
    private String sourceDocNo;
    private String voucherNo;
}
