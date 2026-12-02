package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 固定资产卡片：一物一卡，管到报废。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_asset_card")
public class AssetCard extends BaseEntity {

    private String assetNo;
    private String name;
    private String category;
    private String spec;
    private String unit;
    private java.math.BigDecimal originalValue;
    private String deptName;
    private String custodian;
    private String status;
    private String sourceNo;
    private String acceptNo;
    private String contractNo;
    private String voucherNo;
    private String orgCode;
}
