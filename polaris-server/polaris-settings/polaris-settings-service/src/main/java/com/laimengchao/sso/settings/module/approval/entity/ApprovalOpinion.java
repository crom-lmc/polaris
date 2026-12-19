package com.laimengchao.sso.settings.module.approval.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 常用审批意见。按「通过 / 驳回」分组，可指定归属应用（空 = 全局通用）。
 * 审批人在通过/驳回弹窗里按分组+应用拉取，选中后填入意见框。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cfg_approval_opinion")
public class ApprovalOpinion extends BaseEntity {

    /** 分组：APPROVE 通过 / REJECT 驳回 */
    private String groupType;

    /** 归属应用（appCode），空 = 全局通用 */
    private String appCode;

    /** 意见内容 */
    private String content;

    /** 排序，小的在前 */
    private Integer sort;

    /** 1 启用 / 0 停用 */
    private Integer enabled;
}
