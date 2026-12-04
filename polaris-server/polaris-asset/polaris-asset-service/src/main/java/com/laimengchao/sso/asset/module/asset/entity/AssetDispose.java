package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 资产报废处置（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_dispose")
public class AssetDispose extends BaseEntity {

    private String no;

    private String cardNo;

    private String sourceCheckNo;  // 来源盘点单

    private String method;  // SCRAP/TRANSFER/SALE

    /** 清理凭证金额（净值） */
    private BigDecimal amount;

    /** 固定资产原值核销金额，与预算释放一致 */
    private BigDecimal writeOffAmount;

    private BigDecimal releasedBudget;

    private String voucherNo;

    private String status;

    private String orgCode;
}
