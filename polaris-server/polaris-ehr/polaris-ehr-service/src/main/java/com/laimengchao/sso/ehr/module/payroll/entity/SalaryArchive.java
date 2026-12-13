package com.laimengchao.sso.ehr.module.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 员工薪资档案（HR 录入，五项收入 + 工资卡快照）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ehr_salary_archive")
public class SalaryArchive extends BaseEntity {

    private Long employeeId;
    private String empNo;
    private String name;
    private String orgCode;
    private BigDecimal baseSalary;
    private BigDecimal positionSalary;
    private BigDecimal allowance;
    private BigDecimal performanceSalary;
    private BigDecimal senioritySalary;
    private String bankAccount;
    private String bankName;
    private String bankBranch;
    private LocalDate effectiveFrom;
    /** ACTIVE / INACTIVE */
    private String status;
}
