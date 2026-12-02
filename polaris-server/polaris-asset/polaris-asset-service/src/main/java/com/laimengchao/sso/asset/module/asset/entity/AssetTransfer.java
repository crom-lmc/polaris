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

    private String fromDept;

    private String toDept;

    private String custodian;

    private String status;

    private String orgCode;
}
