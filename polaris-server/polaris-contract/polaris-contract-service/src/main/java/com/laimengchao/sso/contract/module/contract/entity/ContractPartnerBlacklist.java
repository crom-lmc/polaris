package com.laimengchao.sso.contract.module.contract.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 供应商黑名单：一条单据同时承载移入申请与移出申请，状态由审批中心回调推进。
 * <p>
 * 仅 ACTIVE 状态参与「新合同引用」拦截；执行中/已生效合同及其下游收付款、应收应付不回溯校验。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("contract_partner_blacklist")
public class ContractPartnerBlacklist extends BaseEntity {

    /** HMD-yyyy-XXXXXX（settings 单号规则） */
    private String no;
    private String partnerCode;
    /** 供应商名称快照，避免主数据改名后审批快照与列表不一致 */
    private String partnerName;
    private String reason;
    /** true=永久拉黑；false=按起止日期拉黑 */
    private Boolean permanent;
    private LocalDate startDate;
    private LocalDate endDate;
    /** DRAFT/PENDING/ACTIVE/REJECTED/RELEASING/RELEASED */
    private String status;
    private String dept;
    /** 数据权限归属组织，取供应商 orgCode，空则退回当前账号数据范围根 */
    private String orgCode;
    private Long applicantId;
    private String applicantName;
    /** 附件 file_id，逗号分隔 */
    private String fileIds;
    private String releaseReason;
    private Long releaseApplicantId;
    private String releaseApplicantName;
    private LocalDateTime releasedAt;
}
