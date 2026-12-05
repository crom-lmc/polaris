package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 资产调拨（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_transfer")
public class AssetTransfer extends BaseEntity {

    private String no;

    private String cardNo;

    /** 资产名称（建单时从卡片快照，避免卡片后续变更漂移）。 */
    private String assetName;

    /** 原保管人（建单时从卡片快照）。 */
    private String fromCustodian;

    /** 调拨日期。 */
    private String transferDate;

    /** 原成本中心编码。 */
    private String fromCostCenter;

    /** 新成本中心编码。 */
    private String toCostCenter;

    /** 组织名称。 */
    private String orgName;

    private String fromDept;

    private String toDept;

    private String custodian;

    private String status;

    private String orgCode;
}
