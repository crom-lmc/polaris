package com.laimengchao.sso.asset.module.asset.dto;

import lombok.Data;

import java.math.BigDecimal;

/** 资产中心请求对象集中放置。 */
public final class AssetRequests {

    private AssetRequests() {
    }

    @Data
    public static class CardSaveRequest {
        private String name;
        private String category;
        private String spec;
        private String unit;
        private BigDecimal originalValue;
        private String deptName;
        private String custodian;
        private String status;
        private String voucherNo;
        private String orgCode;
    }

    @Data
    public static class InboundSaveRequest {
        private String acceptNo;
        private String contractNo;
        private String itemName;
        private String spec;
        private String unit;
        private Integer qty;
        private BigDecimal amount;
        private String supplierName;
        private String orgCode;
    }

    @Data
    public static class UseSaveRequest {
        private String cardNo;
        private String applicantName;
        private String deptName;
        private String useDate;
        /** 领用类型：领用 / 借用；借用必须填预计归还日期。 */
        private String kind;
        /** 预计归还日期，借用到期提醒与逾期判断依据。 */
        private String expectReturnDate;
        /** 用途，审批必填字段。 */
        private String purpose;
        /** 备注。 */
        private String remark;
        private String orgCode;
    }

    @Data
    public static class ConsumableSaveRequest {
        private String name;
        private String category;
        private String spec;
        private String unit;
        private Integer stock;
        private Integer threshold;
        private String orgCode;
    }

    @Data
    public static class ConsumableOutSaveRequest {
        private Long itemId;
        private Integer qty;
        private String applicantName;
        private String deptName;
        private String orgCode;
    }

    @Data
    public static class ConsumableRestockSaveRequest {
        private Long itemId;
        private Integer qty;
        private String supplier;
        private String remark;
        private String orgCode;
    }

    @Data
    public static class TransferSaveRequest {
        private String cardNo;
        private String assetName;
        private String fromCustodian;
        private String transferDate;
        private String fromCostCenter;
        private String toCostCenter;
        private String orgName;
        private String fromDept;
        private String toDept;
        private String custodian;
        private String status;
        private String orgCode;
    }

    /** 批量调拨：选原保管人 → 勾选其名下多张在库资产 → 划给接收人，一个事务生成多张 WAITING 调拨单。 */
    @Data
    public static class TransferBatchRequest {
        private java.util.List<String> cardNos;
        private String fromCustodian;
        private String toCustodian;
        private String toDept;
        private String toCostCenter;
        private String transferDate;
        private String orgName;
        private String orgCode;
    }

    @Data
    public static class CheckSaveRequest {
        private String checkName;
        private String checkDate;
        private String scope;
        private String checker;
        private Integer planCount;
        private Integer actualCount;
        private String disposeNo;
        private String orgName;
        private String status;
        private String orgCode;
    }

    @Data
    public static class DepreciationSaveRequest {
        private String cardNo;
        private String assetName;
        private String spec;
        private String period;
        private BigDecimal originalValue;
        private BigDecimal residualRate;
        private Integer depMonths;
        private BigDecimal amount;
        private String costCenter;
        private String subject;
        private String voucherNo;
        private String orgCode;
    }

    @Data
    public static class DisposeSaveRequest {
        private String cardNo;
        private String assetName;
        private String spec;
        private BigDecimal originalValue;
        private BigDecimal accumDep;
        private String reason;
        private String applyDate;
        private String costCenter;
        private String sourceCheckNo;
        private String method;
        private BigDecimal amount;
        /** 固定资产原值核销金额，不传时由卡片原值带出 */
        private BigDecimal writeOffAmount;
        private BigDecimal releasedBudget;
        private String voucherNo;
        private String status;
        private String orgCode;
    }

    @Data
    public static class ReconcileRequest {
        private String period;
    }
}
