package com.laimengchao.sso.ehr.module.payroll.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 市场薪资基准：按城市 + 岗位给薪资档案定薪参考。
 * <p>
 * 数据来源：人社部《基于市场招聘薪酬大数据的热门岗位和典型岗位薪酬数据（2026 年第三季度）》
 * 及公开招聘平台薪酬统计，按月固定收入（元/月）落 P25 / P50 / P75 三档。
 * 该表可由 HR 按公司实际口径维护，不写死在代码里。
 * <p>
 * 匹配顺序：城市精确 + 岗位关键词 → 全国 + 岗位关键词 → 城市通用（position_key = '*'）→ 全国通用。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ehr_salary_market")
public class SalaryMarket extends BaseEntity {

    /** 城市，如 北京市 / 上海市 / 深圳市；全国兜底写「全国」 */
    private String city;
    /** 标准岗位名称，如 Java开发工程师、产品经理；通用行写 * */
    private String positionKey;
    /** 岗位别名，逗号分隔，用于与员工岗位文本做包含匹配 */
    private String positionAlias;
    /** 岗位族：TECH 技术 / PRODUCT 产品 / FUNCTION 职能 / OPERATION 运营 / MANUAL 操作，便于通用兜底 */
    private String jobFamily;
    /** 25 分位月薪（元） */
    private BigDecimal p25;
    /** 50 分位月薪（元），推荐值取此档 */
    private BigDecimal p50;
    /** 75 分位月薪（元） */
    private BigDecimal p75;
    /** 生效年月 yyyy-MM，早于该月份的数据不参与匹配 */
    private String effectiveFrom;
    /** ACTIVE / INACTIVE */
    private String status;
    private String remark;
}
