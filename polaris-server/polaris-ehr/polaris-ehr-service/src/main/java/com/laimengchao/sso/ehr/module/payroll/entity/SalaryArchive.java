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
    /** ACTIVE / INACTIVE（在职生命周期口径，与 approvalStatus 相互独立） */
    private String status;

    /** 审批状态：DRAFT 草稿 / APPROVING 审批中 / EFFECTIVE 已生效（锁定编辑）/ REJECTED 已驳回 */
    private String approvalStatus;
    /** 制单人（提交审批时冻结） */
    private Long applicantId;
    private String applicantName;
    /** 变更事由：新建为空，发起变更时必填 */
    private String changeRemark;
    /**
     * 待生效变更快照（JSON）：发起变更时写入五项薪资 + 工资卡 + 生效日期，
     * 审批通过后覆盖正式列并清空；新建/草稿编辑该列为空。
     */
    private String pendingJson;
}
