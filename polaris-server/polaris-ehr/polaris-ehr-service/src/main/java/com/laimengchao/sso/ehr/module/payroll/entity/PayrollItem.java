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
    /** 薪资异动-奖励类合计（奖金/奖项/补发，正数） */
    private BigDecimal bonus;
    /** 薪资异动-调整合计（上月多发扣回为负、其他调整为带符号金额） */
    private BigDecimal adjustment;
    /** 异动事由摘要 */
    private String changeRemark;
    private BigDecimal gross;
    private BigDecimal social;
    /** 社保分项说明（养老320.00+医疗80.00…），未自动计算时为空 */
    private String socialDetail;
    private BigDecimal tax;
    private BigDecimal otherDeduct;
    /** 考勤缺勤扣款：按月应出勤天数、每日 640 分钟折算到分钟，独立于手工其他扣款 */
    private BigDecimal attendanceDeduct;
    /** 月度考勤快照：应出勤天数 */
    private BigDecimal shouldDays;
    /** 月度考勤快照：实际出勤天数 */
    private BigDecimal actualDays;
    /** 月度考勤快照：请假天数 */
    private BigDecimal leaveDays;
    /** 月度考勤快照：缺勤天数 */
    private BigDecimal absentDays;
    /** 月度考勤快照：缺勤分钟数（按日结果精确汇总） */
    private Integer absentMinutes;
    /** 月度考勤快照：迟到分钟数 */
    private Integer lateMinutes;
    /** 月度考勤快照：加班小时数 */
    private BigDecimal overtimeHours;
    /** 月度考勤是否已由 HR 确认：0/1 */
    private Integer attendanceConfirmed;
    private BigDecimal net;
    private String bankAccount;
    private String bankName;
    /** NONE / PENDING / PAID / FAILED */
    private String paymentStatus;
    /** PENDING / CONFIRMED / AUTO_CONFIRMED */
    private String confirmStatus;
    /** 员工确认时间（含自动确认） */
    private java.time.LocalDateTime confirmedAt;
    /** 确认待办发送时间（非空表示本月待办已发，防重复） */
    private java.time.LocalDateTime confirmNoticeAt;
    /** 员工确认备注/异议说明 */
    private String confirmRemark;
}
