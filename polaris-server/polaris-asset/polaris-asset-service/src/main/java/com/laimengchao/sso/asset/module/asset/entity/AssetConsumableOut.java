package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 低值易耗品领用出库：生成费用单号与凭证。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_consumable_out")
public class AssetConsumableOut extends BaseEntity {

    private String no;
    private Long itemId;
    private String itemName;
    private Integer qty;
    private String applicantName;
    private String deptName;
    private String expenseNo;
    private String voucherNo;
    private String orgCode;
}
