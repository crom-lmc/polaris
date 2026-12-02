package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 入库单：由合同验收单派生，不手工虚构来源。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_inbound")
public class AssetInbound extends BaseEntity {

    private String no;
    private String acceptNo;
    private String contractNo;
    private String itemName;
    private String spec;
    private String unit;
    private Integer qty;
    private java.math.BigDecimal amount;
    private String supplierName;
    private String status;
    private String orgCode;
}
