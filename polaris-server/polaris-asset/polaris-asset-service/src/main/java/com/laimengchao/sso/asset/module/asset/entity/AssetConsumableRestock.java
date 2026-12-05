package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 低值易耗品库存补充：不新建物品，只补充既有物品库存并留痕。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_consumable_restock")
public class AssetConsumableRestock extends BaseEntity {

    private String no;
    private Long itemId;
    private String itemName;
    private Integer qty;
    private String supplier;
    private String operatorName;
    private String remark;
    private String orgCode;
}
