package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableField;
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
    /** 同合同应付单号（逗号分隔），由财务凭证链路回写 */
    private String apNo;
    /** 同合同入账凭证号（逗号分隔） */
    private String voucherNo;
    /** 关联资产卡片号（逗号分隔），按 source_no 关联，不落库 */
    @TableField(exist = false)
    private String cardNos;
}
