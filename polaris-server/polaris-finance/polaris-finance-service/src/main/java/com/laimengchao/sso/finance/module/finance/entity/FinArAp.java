package com.laimengchao.sso.finance.module.finance.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 应收应付单：YS/YF-yyyyMMdd-XXXXXX，账龄按 date 派生，核销累计写 written_off_amount。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("fin_ar_ap")
public class FinArAp extends BaseEntity {

    private String no;
    /** 往来单位名称/编码 */
    private String party;
    /** 应收 AR / 应付 AP */
    private String type;
    private BigDecimal amount;
    private String contractNo;
    /** 来源付款申请单号 FK-yyyy-XXXXXX（应付单按单笔申请建单，防重复） */
    private String paymentPlanNo;
    private String voucherNo;
    /** DRAFT/PENDING/APPROVED/REJECTED/POSTED/PAID */
    private String status;
    private LocalDate date;
    private String subject;
    private String summary;
    /** 附件 file_id 列表（逗号分隔） */
    private String fileIds;
    private String paymentStage;
    /** 发票号 */
    private String invoiceNo;
    /** 发票类型（settings 字典 finance.invoice_type） */
    private String invoiceType;
    /** 账期天数 */
    private Integer creditDays;
    /** 到期日（由发生日期 + 账期天数派生；手工账期可直填） */
    private LocalDate dueDate;
    private String creator;
    private String dept;
    /** 累计已核销金额，余额 = amount - written_off_amount */
    private BigDecimal writtenOffAmount;
    private String orgCode;
}
