package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 账实核对（三期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_reconcile")
public class AssetReconcile extends BaseEntity {

    private String period;  // yyyy-MM

    private BigDecimal ledgerGross;

    private BigDecimal financeGross;

    private BigDecimal diffAmount;

    private String status;

    private String orgCode;
}
