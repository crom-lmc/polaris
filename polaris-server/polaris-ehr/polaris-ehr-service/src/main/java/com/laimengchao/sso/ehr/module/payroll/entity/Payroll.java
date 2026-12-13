package com.laimengchao.sso.ehr.module.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 薪资核算单主表。状态机：DRAFT→APPROVING→FINANCE_PROCESSING→PAID；驳回/撤回→REJECTED；失败→FINANCE_FAILED。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ehr_payroll")
public class Payroll extends BaseEntity {

    private String no;
    private String period;
    private String title;
    private Integer headCount;
    private BigDecimal totalGross;
    private BigDecimal totalDeduct;
    private BigDecimal totalNet;
    private Long applicantId;
    private String applicantName;
    private String dept;
    private String orgCode;
    /** DRAFT / APPROVING / REJECTED / FINANCE_PROCESSING / FINANCE_FAILED / PAID */
    private String status;
    /** NONE / PENDING / SUCCESS / FAILED */
    private String financeStatus;
    private String financeError;
    private Integer financeRetryCount;
    private LocalDateTime financeProcessedAt;
    /** 审批实例号（回显用，非权威） */
    private String approvalInstanceId;
    /** 前端控制：是否可撤回 / 是否可删除 */
    private Integer canWithdraw;
    private Integer canDelete;
    private String payableNo;
    private String paymentNo;
    private String voucherNo;
    private String voucherSsNo;
}
