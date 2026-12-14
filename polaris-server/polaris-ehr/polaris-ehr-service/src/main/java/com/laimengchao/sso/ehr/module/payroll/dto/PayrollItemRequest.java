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
    /** 薪资异动-奖励类合计，留空则从已生效异动自动带入 */
    private BigDecimal bonus;
    /** 薪资异动-调整合计（可为负），留空则从已生效异动自动带入 */
    private BigDecimal adjustment;
    /** 异动事由摘要，留空则自动汇总 */
    private String changeRemark;
    /** 应发合计：留空则按五项收入 + 异动自动求和 */
    private BigDecimal gross;
    /** 个人社保/公积金扣款：留空则按员工参保城市+部门配置自动计算 */
    private BigDecimal social;
    /** 社保分项说明，前端透传；自动计算时由后端覆盖 */
    private String socialDetail;
    /** 个税：留空则按累计预扣法自动计算（不考虑专项附加扣除） */
    private BigDecimal tax;
    private BigDecimal otherDeduct;
    /** 月度考勤快照：应出勤天数（考勤扣款分母） */
    private BigDecimal shouldDays;
    private BigDecimal actualDays;
    private BigDecimal leaveDays;
    private BigDecimal absentDays;
    /** 缺勤分钟数：服务端按 固定工资/应出勤天数/640×缺勤分钟 计算考勤扣款 */
    private Integer absentMinutes;
    private Integer lateMinutes;
    private BigDecimal overtimeHours;
    private Integer attendanceConfirmed;
    /** 实发：留空则按 gross - 社保 - 个税 - 其他扣款 - 考勤扣款自动计算 */
    private BigDecimal net;
    private String bankAccount;
    private String bankName;
}
