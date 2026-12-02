package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 低值易耗品库存：领用后走费用，不进固定资产台账。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_consumable")
public class AssetConsumable extends BaseEntity {

    private String name;
    private String category;
    private String spec;
    private String unit;
    private Integer stock;
    private Integer threshold;
    private String orgCode;
}
