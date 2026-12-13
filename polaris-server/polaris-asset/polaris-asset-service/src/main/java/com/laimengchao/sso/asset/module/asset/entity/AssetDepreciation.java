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

    /** 建单时从资产卡片快照带出，卡片后续变更不影响历史折旧明细。 */
    private String assetName;

    /** 规格型号快照。 */
    private String spec;

    private String period;  // yyyy-MM

    /** 原值快照。 */
    private BigDecimal originalValue;

    /** 残值率快照（百分数，5 表示 5%）。 */
    private BigDecimal residualRate;

    /** 折旧年限快照（月）。 */
    private Integer depMonths;

    /** 本期折旧额。 */
    private BigDecimal amount;

    /** 成本中心快照。 */
    private String costCenter;

    /** 折旧科目，默认固定资产。 */
    private String subject;

    private String voucherNo;

    private String orgCode;

    /** 单据状态 DRAFT/EDITING/APPROVING/REJECTED/FINANCE_PROCESSING/POSTED/FINANCE_FAILED */
    private String status;

    /** 制单人账号ID（删除权限判定） */
    private Long applicantId;

    /** 关联审批实例ID（详情抽屉跳转用） */
    private Long approvalInstanceId;

    /** NONE/PENDING/SUCCESS/FAILED/HISTORICAL */
    private String financeStatus;

    private String financeError;

    private Integer financeRetryCount;

    private java.time.LocalDateTime financeProcessedAt;
}
