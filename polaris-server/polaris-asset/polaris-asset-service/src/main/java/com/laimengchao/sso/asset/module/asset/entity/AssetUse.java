package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 资产领用归还单。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_use")
public class AssetUse extends BaseEntity {

    private String no;
    private String cardNo;
    private String assetName;
    private String applicantName;
    private String deptName;
    private String useDate;
    private String returnDate;
    private String status;
    private String orgCode;
}
