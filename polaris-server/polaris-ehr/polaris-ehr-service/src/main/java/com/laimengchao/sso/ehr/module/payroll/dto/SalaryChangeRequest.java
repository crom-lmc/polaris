package com.laimengchao.sso.ehr.module.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 薪资异动录入/编辑入参。 */
@Data
public class SalaryChangeRequest {

    private Long id;
    @NotNull(message = "员工必选")
    private Long employeeId;
    @NotBlank(message = "归属核算月份必填，格式 yyyy-MM")
    private String period;
    @NotBlank(message = "异动类型必填")
    private String type;
    @NotBlank(message = "事由必填，如奖项名称或上月多发/少发说明")
    private String reason;
    @NotNull(message = "金额必填")
    private BigDecimal amount;
    private String sourceNo;
    private LocalDate occurrenceDate;
    private String remark;
}
