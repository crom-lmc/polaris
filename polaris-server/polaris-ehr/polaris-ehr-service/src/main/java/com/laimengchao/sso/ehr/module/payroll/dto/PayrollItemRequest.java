package com.laimengchao.sso.ehr.module.payroll.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/** 薪资核算明细行入参。 */
@Data
public class PayrollItemRequest {

    /** 编辑时带明细ID；新增留空 */
    private Long id;
    @NotNull(message = "员工必选")
    private Long employeeId;
    /** 快照：留空则从薪资档案/员工档案带入 */
    private String empNo;
    private String name;
    private String orgCode;
    private BigDecimal base;
    private BigDecimal position;
    private BigDecimal allowance;
    private BigDecimal performance;
    private BigDecimal seniority;
    /** 应发合计：留空则按五项收入自动求和 */
    private BigDecimal gross;
    private BigDecimal social;
    private BigDecimal tax;
    private BigDecimal otherDeduct;
    /** 实发：留空则按 gross - 三项扣款自动计算 */
    private BigDecimal net;
    private String bankAccount;
    private String bankName;
}
