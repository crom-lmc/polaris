package com.laimengchao.sso.ehr.module.payroll.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 薪资档案新增/编辑入参。 */
@Data
public class SalaryArchiveRequest {

    /** 编辑时带档案ID；新增留空 */
    private Long id;
    @NotNull(message = "员工必选")
    private Long employeeId;
    private BigDecimal baseSalary;
    private BigDecimal positionSalary;
    private BigDecimal allowance;
    private BigDecimal performanceSalary;
    private BigDecimal senioritySalary;
    /** 工资卡快照：留空则从 ehr_emp_bank 工资卡带入 */
    private String bankAccount;
    private String bankName;
    private String bankBranch;
    private LocalDate effectiveFrom;
    private String status;
    /** 发起变更时必填的变更事由 */
    private String changeRemark;
}
