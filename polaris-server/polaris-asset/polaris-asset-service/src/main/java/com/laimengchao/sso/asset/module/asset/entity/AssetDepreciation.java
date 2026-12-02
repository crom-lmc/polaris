package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 资产折旧明细（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_depreciation")
public class AssetDepreciation extends BaseEntity {

    private String cardNo;

    private String period;  // yyyy-MM

    private BigDecimal amount;

    private String voucherNo;

    private String orgCode;
}
