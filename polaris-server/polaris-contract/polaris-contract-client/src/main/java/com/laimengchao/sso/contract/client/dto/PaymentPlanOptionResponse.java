package com.laimengchao.sso.contract.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 付款申请候选：财务手工建应付单时按单笔 FK 单带出金额。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentPlanOptionResponse {

    /** 付款申请单号 FK-yyyy-XXXXXX */
    private String no;
    private String contractNo;
    /** PREPAY / GOODS / ACCEPT / WARRANTY */
    private String stage;
    private BigDecimal amount;
    private String dueDate;
    /** APPROVED（已审批待付） */
    private String status;
    /** 已建应付单金额合计（财务域填充，合同域不填） */
    private BigDecimal createdAmount;
    /** 剩余可建应付金额 = amount - createdAmount（财务域填充） */
    private BigDecimal remainAmount;
}
