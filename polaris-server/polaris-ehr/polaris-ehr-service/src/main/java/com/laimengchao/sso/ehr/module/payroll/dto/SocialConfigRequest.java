package com.laimengchao.sso.ehr.module.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/** 社保配置入参：城市必填，部门可选。比例为个人缴纳比例（如 0.08 表示 8%）。 */
@Data
public class SocialConfigRequest {

    private Long id;
    @NotBlank(message = "参保城市必填")
    private String city;
    /** 部门组织编码，留空表示全市通用 */
    private String orgCode;
    /** 部门名称快照，选填 */
    private String orgName;
    @NotNull(message = "社保基数必填")
    private BigDecimal base;
    /** 各险种基数，留空（null）表示继承通用 base */
    private BigDecimal pensionBase;
    private BigDecimal medicalBase;
    private BigDecimal unemploymentBase;
    private BigDecimal injuryBase;
    private BigDecimal maternityBase;
    private BigDecimal housingBase;
    private BigDecimal pensionRate;
    private BigDecimal medicalRate;
    private BigDecimal unemploymentRate;
    private BigDecimal injuryRate;
    private BigDecimal maternityRate;
    private BigDecimal housingRate;
    private String status;
    private String remark;
}
