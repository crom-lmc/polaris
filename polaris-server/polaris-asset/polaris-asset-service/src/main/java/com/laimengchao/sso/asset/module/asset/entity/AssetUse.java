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
    /** 领用 / 借用；借用必须填预计归还日期。 */
    private String kind;
    private String expectReturnDate;
    private String purpose;
    private String remark;
    private String returnDate;
    /** 审批实例号；审批模式发起后由 settings 实例号回写。 */
    private String approvalInstanceId;
    private String status;
    private String orgCode;
}
