package com.laimengchao.sso.asset.module.asset.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

/** 资产维修（二期）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ast_repair")
public class AssetRepair extends BaseEntity {

    private String no;

    private String cardNo;

    /** 审批实例号；库列沿用历史列名 ticket_no，兼容存量数据。 */
    @TableField("ticket_no")
    private String approvalInstanceId;

    private String fault;

    private String vendor;

    private BigDecimal amount;

    private String status;

    private String orgCode;
}
