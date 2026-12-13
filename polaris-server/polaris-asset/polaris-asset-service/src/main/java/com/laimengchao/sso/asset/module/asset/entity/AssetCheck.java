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

    /** 盘点范围（部门/区域/类别描述） */
    private String scope;

    /** 盘点人姓名 */
    private String checker;

    /** 应盘数 */
    private Integer planCount;

    /** 实盘数 */
    private Integer actualCount;

    /** 盘盈 = max(实盘 - 应盘, 0) */
    private Integer profitCount;

    /** 盘亏 = max(应盘 - 实盘, 0) */
    private Integer lossCount;

    /** 关联处置单号 */
    private String disposeNo;

    /** 组织名称快照（编码存 orgCode） */
    private String orgName;

    private String status;

    private String orgCode;

    /** 制单人账号ID（删除权限判定） */
    private Long applicantId;

    /** 关联审批实例ID（详情抽屉跳转用） */
    private Long approvalInstanceId;

    /** 盘点部门快照（审批用） */
    private String dept;

    /** NONE/PENDING/SUCCESS/FAILED/HISTORICAL */
    private String financeStatus;

    private String financeError;

    private Integer financeRetryCount;

    private java.time.LocalDateTime financeProcessedAt;

    /** 盘亏待处置标记 NONE/PENDING/DONE */
    private String lossTodo;
}
