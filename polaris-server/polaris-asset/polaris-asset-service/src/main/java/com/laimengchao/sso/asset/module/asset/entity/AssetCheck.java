package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 资产盘点（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_check")
public class AssetCheck extends BaseEntity {

    private String no;

    private String checkName;

    private String checkDate;

    private String status;

    private String orgCode;
}
