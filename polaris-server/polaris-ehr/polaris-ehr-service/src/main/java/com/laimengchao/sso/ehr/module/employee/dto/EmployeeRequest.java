package com.laimengchao.sso.ehr.module.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/** 员工新增/编辑入参。openAccount=false 时只建档不开户（入职流程未走完等场景） */
@Data
public class EmployeeRequest {

    /**
     * 工号已废弃手动填写：前端禁用、后端一律忽略此字段，统一由系统自动生成。
     * 字段保留只为老客户端兼容（传了也不生效）。
     */
    private String empNo;

    @NotBlank(message = "姓名必填")
    private String name;

    private Integer gender;
    private String mobile;
    private String email;
    private String nativePlace;
    /** 籍贯-省（身份证地址码自动带出，可手动改） */
    private String nativeProvince;
    /** 籍贯-市（身份证地址码自动带出，禁改） */
    private String nativeCity;
    /** 籍贯-区/县（身份证地址码自动带出，禁改） */
    private String nativeDistrict;
    /** 参保城市（社保配置按此匹配，与籍贯无关） */
    private String socialCity;
    /** 籍贯-详细地址 */
    private String nativeDetail;
    private String idCard;
    /** yyyy-MM-dd；为空且身份证合法时由身份证推导 */
    private String birthday;
    private String nation;
    private String maritalStatus;
    private String politicalStatus;
    private String education;
    private String emergencyContact;
    private String emergencyPhone;
    private String currentAddress;

    @NotNull(message = "所属组织必填")
    private Long orgId;

    private String position;
    /** yyyy-MM-dd */
    private String hireDate;

    /** 司龄起算日（默认入职日） */
    private String seniorityStartDate;
    /** 首次参加工作日期（含前司，社保核定；法定年假档位依据） */
    private String firstWorkDate;
    /**
     * 试用期时长（月）：1-12。免试用期（exemptProbation=true）时无需传。
     * 提交入职前后端会校验必填且合法。
     */
    private Integer probationMonths;
    /** 是否免试用期：true 时入职审批通过后直接转正式（40），无需走试用期 */
    private Boolean exemptProbation;
    private Integer status;
    private String remark;

    /* ---------- 入职时录入的薪资组成（同步写入 ehr_salary_archive） ---------- */
    /** 基本工资 */
    private BigDecimal baseSalary;
    /** 岗位工资 */
    private BigDecimal positionSalary;
    /** 补贴 */
    private BigDecimal allowance;
    /** 绩效工资 */
    private BigDecimal performanceSalary;
    /** 工龄工资 */
    private BigDecimal senioritySalary;

    /** 是否同时开通统一账号，默认 true */
    private Boolean openAccount;
    /** 初始密码（留空则服务端随机生成，仅在响应里返回一次） */
    private String password;
}
