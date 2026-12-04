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

    /** 台账全量原值（含已处置），仅供追溯，不参与差异 */
    private BigDecimal ledgerTotal;

    /** 在账原值（排除已报废/盘亏核销） */
    private BigDecimal ledgerGross;

    /** 财务固定资产科目核销后余额 */
    private BigDecimal financeGross;

    /** 已核销固定资产原值 */
    private BigDecimal financeWriteOff;

    /** 清理凭证净值（单列展示，不进原值对账） */
    private BigDecimal clearingNet;

    private BigDecimal diffAmount;

    private String status;

    private String remark;

    private String orgCode;
}
