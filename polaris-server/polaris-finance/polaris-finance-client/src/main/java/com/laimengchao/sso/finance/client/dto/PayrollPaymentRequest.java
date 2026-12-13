package com.laimengchao.sso.finance.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/** 发薪付款单创建请求。按 sourceDocNo（薪资单号）幂等。 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PayrollPaymentRequest {

    /** 薪资单号 */
    private String no;
    /** 员工姓名（付款抬头；多员工发薪汇总抬头为「薪资-<期间>」） */
    private String party;
    private BigDecimal amount;
    /** 计划付款日期 yyyy-MM-dd */
    private String dueDate;
    private String summary;
    private String orgCode;
    /** 来源单据号：薪资单号，幂等键 */
    private String sourceDocNo;
}
