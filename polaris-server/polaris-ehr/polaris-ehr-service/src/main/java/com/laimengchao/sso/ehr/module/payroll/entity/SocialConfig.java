package com.laimengchao.sso.ehr.module.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 社保配置：城市必填，部门可选。
 * <p>
 * 匹配优先级：城市 + 部门精确匹配 → 城市通用配置。比例为个人缴纳比例（0.08 表示 8%），
 * 公司承担部分不在员工薪资扣款中使用。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ehr_social_config")
public class SocialConfig extends BaseEntity {

    /** 参保城市（必填），如 北京市 / 上海市 / 深圳市 */
    private String city;
    /** 部门组织编码（可选；为空表示全市通用） */
    private String orgCode;
    /** 部门名称快照，便于列表展示 */
    private String orgName;
    /** 通用申报基数；各险种基数为空时继承此值 */
    private BigDecimal base;
    /** 养老申报基数，为空继承 base */
    private BigDecimal pensionBase;
    /** 医疗申报基数，为空继承 base */
    private BigDecimal medicalBase;
    /** 失业申报基数，为空继承 base */
    private BigDecimal unemploymentBase;
    /** 工伤申报基数，为空继承 base */
    private BigDecimal injuryBase;
    /** 生育申报基数，为空继承 base */
    private BigDecimal maternityBase;
    /** 公积金申报基数，为空继承 base */
    private BigDecimal housingBase;
    /** 养老个人比例 */
    private BigDecimal pensionRate;
    /** 医疗个人比例 */
    private BigDecimal medicalRate;
    /** 失业个人比例 */
    private BigDecimal unemploymentRate;
    /** 工伤个人比例（多数地区为 0） */
    private BigDecimal injuryRate;
    /** 生育个人比例（多数地区为 0） */
    private BigDecimal maternityRate;
    /** 住房公积金个人比例 */
    private BigDecimal housingRate;
    /** ACTIVE / INACTIVE */
    private String status;
    private String remark;
}
