package com.laimengchao.sso.settings.module.sla.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 服务台 SLA 阈值配置：一行一条，作用域分全局默认 / 分类 / 事项三级。
 * <p>
 * 取阈值优先级：事项(itemCode) → 分类(IT/AD/HR) → 全局默认(GLOBAL)。
 * 全局默认行必有且必填（builtIn=1，禁删），未配具体分类/事项时一律回退到它。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cfg_sla_threshold")
public class SlaThreshold extends BaseEntity {

    /** 作用域：GLOBAL 全局默认 / CATEGORY 分类 / ITEM 事项 */
    private String scope;

    /**
     * 作用域目标：GLOBAL 固定为空；CATEGORY 为分类编码（IT/AD/HR，与事项编码前缀一致）；
     * ITEM 为事项编码（如 IT-04）。
     */
    private String targetCode;

    /** 展示名：全局默认 / IT 服务 / IT-04 网络故障 */
    private String targetName;

    /** SLA 阈值（小时），首次响应耗时不超过该值即达标；必须 > 0 */
    private Integer slaHours;

    /** 1 启用 / 0 停用 */
    private Integer enabled;

    /** 1 内置（全局默认行，禁删）/ 0 自定义 */
    private Integer builtIn;

    private Integer sort;
}
