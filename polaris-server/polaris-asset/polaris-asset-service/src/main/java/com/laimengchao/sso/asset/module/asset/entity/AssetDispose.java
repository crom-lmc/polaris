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

    /** 建单时从资产卡片快照带出，卡片后续变更不影响历史报废单。 */
    private String assetName;

    /** 规格型号快照。 */
    private String spec;

    /** 原值快照。 */
    private BigDecimal originalValue;

    /** 累计折旧快照。 */
    private BigDecimal accumDep;

    /** 报废原因。 */
    private String reason;

    /** 申请日期 yyyy-MM-dd。 */
    private String applyDate;

    /** 成本中心快照。 */
    private String costCenter;

    private String sourceCheckNo;  // 来源盘点单

    private String method;  // 报废/变卖（中文展示；调拨已由独立调拨管理承接）

    /** 清理凭证金额（净值） */
    private BigDecimal amount;

    /** 固定资产原值核销金额，与预算释放一致 */
    private BigDecimal writeOffAmount;

    private BigDecimal releasedBudget;

    private String voucherNo;

    private String status;

    private String orgCode;
}
