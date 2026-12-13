package com.laimengchao.sso.ehr.module.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/** 薪资核算单新增/编辑入参。 */
@Data
public class PayrollSaveRequest {

    private Long id;
    @NotBlank(message = "核算月份必填")
    private String period;
    private String title;
    @NotEmpty(message = "至少录入一条薪资明细")
    private List<PayrollItemRequest> items;
    private String remark;
}
