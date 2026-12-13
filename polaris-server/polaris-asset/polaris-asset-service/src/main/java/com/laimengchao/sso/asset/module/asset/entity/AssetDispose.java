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

    /** 制单人账号ID：删除权限按制单人判定（雪花ID，禁止前端传姓名比对） */
    private Long applicantId;

    /** 报废部门快照：预算释放 uses */
    private String dept;

    /** 预算年度快照：建单时从卡片入库年度固化，跨年不重算 */
    private Integer budgetYear;

    /** 财务闭环状态：NONE/PENDING/SUCCESS/FAILED/HISTORICAL */
    private String financeStatus;

    /** 财务处理失败原因 */
    private String financeError;

    /** 财务处理重试次数 */
    private Integer financeRetryCount;

    /** 财务闭环成功时间 */
    private java.time.LocalDateTime financeProcessedAt;

    /** 固定资产核销凭证号 */
    private String writeOffVoucherNo;

    /** 固定资产清理凭证号（与 voucherNo 双写兼容） */
    private String clearingVoucherNo;

    /** 关联审批实例ID（详情抽屉跳转审批详情） */
    private Long approvalInstanceId;
}
