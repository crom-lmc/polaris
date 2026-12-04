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
    public static class TransferSaveRequest {
        private String cardNo;
        private String fromDept;
        private String toDept;
        private String custodian;
        private String status;
        private String orgCode;
    }

    @Data
    public static class RepairSaveRequest {
        private String cardNo;
        private String approvalInstanceId;
        private String fault;
        private String vendor;
        private BigDecimal amount;
        private String status;
        private String orgCode;
    }

    @Data
    public static class CheckSaveRequest {
        private String checkName;
        private String checkDate;
        private String status;
        private String orgCode;
    }

    @Data
    public static class DepreciationSaveRequest {
        private String cardNo;
        private String period;
        private BigDecimal amount;
        private String voucherNo;
        private String orgCode;
    }

    @Data
    public static class DisposeSaveRequest {
        private String cardNo;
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
