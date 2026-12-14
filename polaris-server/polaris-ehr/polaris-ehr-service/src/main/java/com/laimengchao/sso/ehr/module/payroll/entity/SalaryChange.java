package com.laimengchao.sso.ehr.module.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 薪资异动：奖金/奖项、上月多发少发调整等，归属到某个核算月份并入薪资核算单。
 * <p>
 * type：BONUS(奖金) / AWARD(奖项奖金) / REISSUE(补发) / DEDUCT(多发扣回)；REISSUE 金额为正，DEDUCT 金额为负或录入正数按扣回处理。
 * status：ACTIVE(已生效待并入) / VOID(已作废) / APPLIED(已并入薪资单)。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ehr_salary_change")
public class SalaryChange extends BaseEntity {

    private Long employeeId;
    private String empNo;
    private String name;
    private String orgCode;
    /** 归属核算月份 yyyy-MM */
    private String period;
    /** BONUS / AWARD / REISSUE / DEDUCT */
    private String type;
    /** 奖项名称 / 多发少发原因 */
    private String reason;
    /** 金额：奖金与补发为正，扣回为负（录入正数时后端按扣回取负） */
    private BigDecimal amount;
    /** ACTIVE / VOID / APPLIED */
    private String status;
    /** 来源单据/奖项编号，选填 */
    private String sourceNo;
    private Long applicantId;
    private String applicantName;
    /** 并入的薪资单号 */
    private String appliedPayrollNo;
    private Long appliedPayrollId;
    /** 奖项/多发少发发生日期 */
    private LocalDate occurrenceDate;
    private String remark;
}
