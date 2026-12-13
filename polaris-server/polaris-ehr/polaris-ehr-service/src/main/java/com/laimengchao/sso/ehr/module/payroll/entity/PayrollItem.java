package com.laimengchao.sso.ehr.module.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/** 薪资核算明细（每人一行）。五项收入 + 三项扣款 + 实发。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ehr_payroll_item")
public class PayrollItem extends BaseEntity {

    private Long payrollId;
    private Long employeeId;
    private String empNo;
    private String name;
    private String orgCode;
    private BigDecimal base;
    private BigDecimal position;
    private BigDecimal allowance;
    private BigDecimal performance;
    private BigDecimal seniority;
    private BigDecimal gross;
    private BigDecimal social;
    private BigDecimal tax;
    private BigDecimal otherDeduct;
    private BigDecimal net;
    private String bankAccount;
    private String bankName;
    /** NONE / PENDING / PAID / FAILED */
    private String paymentStatus;
}
