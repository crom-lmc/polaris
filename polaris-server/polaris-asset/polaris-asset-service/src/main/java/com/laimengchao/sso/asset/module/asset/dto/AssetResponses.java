package com.laimengchao.sso.asset.module.asset.dto;

import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetCheck;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumable;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableOut;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableRestock;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.entity.AssetInbound;
import com.laimengchao.sso.asset.module.asset.entity.AssetReconcile;
import com.laimengchao.sso.asset.module.asset.entity.AssetTransfer;
import com.laimengchao.sso.asset.module.asset.entity.AssetUse;
import com.laimengchao.sso.common.PageResult;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

/** 资产中心 Controller 响应对象集中放置，Controller 不直接返回 Entity/Map/DTO。 */
public final class AssetResponses {

    private AssetResponses() {
    }

    public static <T, R> PageResult<R> page(PageResult<T> page, Function<T, R> converter) {
        if (page == null) {
            return null;
        }
        List<R> records = page.getRecords() == null ? List.of() : page.getRecords().stream().map(converter).toList();
        return PageResult.of(records, page.getTotal(), page.getPage(), page.getSize());
    }

    @Data
    public static class DashboardResponse {
        private int cardCount;
        private BigDecimal gross;
        private long idle;
        private long inUse;
        private long disposed;

        /** 以下为概览页全量聚合（不受列表分页 size 影响）。 */
        private BigDecimal inBookOriginalValue;
        private BigDecimal netValue;
        private long repairing;
        private long toDispose;
        private long lowStock;
        private BigDecimal releasedBudget;
        private java.util.List<CategoryStat> categoryStats;
        private java.util.List<CostCenterStat> costCenterStats;

        @Data
        public static class CategoryStat {
            private String category;
            private long count;
            private BigDecimal value;
        }

        @Data
        public static class CostCenterStat {
            private String code;
            private String name;
            private long cards;
            private BigDecimal value;
        }
    }

    /** 入库单新建时选择的合同验收单选项，供应商/物料信息由合同域提供。 */
    @Data
    public static class AcceptanceOptionResponse {
        private String no;
        private String contractNo;
        private String supplierName;
        private String itemName;
        private String spec;
        private String unit;
        private BigDecimal qty;
        /** 本批验收到货金额，转固原值来源 */
        private BigDecimal amount;
        private String date;
        private String categoryCode;
        private String categoryName;
        private boolean inboundEligible;
        private String inboundLabel;
    }

    @Data
    public static class SsoExchangeResponse {
        private String accessToken;
        private String refreshToken;
        private String tokenType;
        private Long expiresIn;

        public static SsoExchangeResponse of(java.util.Map<String, Object> source) {
            SsoExchangeResponse r = new SsoExchangeResponse();
            if (source == null) {
                return r;
            }
            r.setAccessToken((String) source.get("accessToken"));
            r.setRefreshToken((String) source.get("refreshToken"));
            r.setTokenType((String) source.get("tokenType"));
            Object expiresIn = source.get("expiresIn");
            if (expiresIn instanceof Number number) {
                r.setExpiresIn(number.longValue());
            } else if (expiresIn != null && !expiresIn.toString().isBlank()) {
                try {
                    r.setExpiresIn(Long.valueOf(expiresIn.toString()));
                } catch (NumberFormatException ignored) {
                    r.setExpiresIn(null);
                }
            }
            return r;
        }
    }

    @Data
    public static class CardResponse {
        private String id;
        private String assetNo;
        private String name;
        private String category;
        private String spec;
        private String unit;
        private BigDecimal originalValue;
        private String deptName;
        private String custodian;
        private String status;
        private String sourceNo;
        private String acceptNo;
        private String contractNo;
        private String voucherNo;
        private String orgCode;
        private String createdAt;

        public static CardResponse from(AssetCard e) {
            CardResponse r = new CardResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            r.setCreatedAt(dateTime(e));
            return r;
        }
    }

    @Data
    public static class InboundResponse {
        private String id;
        private String no;
        private String acceptNo;
        private String contractNo;
        private String itemName;
        private String spec;
        private String unit;
        private Integer qty;
        private BigDecimal amount;
        private String supplierName;
        private String status;
        private String orgCode;
        private String createdAt;

        public static InboundResponse from(AssetInbound e) {
            InboundResponse r = new InboundResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            r.setCreatedAt(dateTime(e));
            return r;
        }
    }

    @Data
    public static class UseResponse {
        private String id;
        private String no;
        private String cardNo;
        private String assetName;
        private String applicantName;
        private String deptName;
        private String useDate;
        private String kind;
        private String expectReturnDate;
        private String purpose;
        private String remark;
        private String returnDate;
        private String status;
        private String orgCode;
        /** 审批实例号：领用审批发起后由 settings 实例号回写，列表/详情直接展示。 */
        private String approvalInstanceId;
        private String createdAt;

        public static UseResponse from(AssetUse e) {
            UseResponse r = new UseResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            r.setCreatedAt(dateTime(e));
            return r;
        }
    }

    @Data
    public static class ConsumableResponse {
        private String id;
        private String name;
        private String category;
        private String spec;
        private String unit;
        private Integer stock;
        private Integer threshold;
        private String orgCode;

        public static ConsumableResponse from(AssetConsumable e) {
            ConsumableResponse r = new ConsumableResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            return r;
        }
    }

    @Data
    public static class ConsumableOutResponse {
        private String id;
        private String no;
        private String itemId;
        private String itemName;
        private Integer qty;
        private String applicantName;
        private String deptName;
        private String expenseNo;
        private String voucherNo;
        private String orgCode;
        /** 领用时间（出库单创建时间）。 */
        private String createdAt;

        public static ConsumableOutResponse from(AssetConsumableOut e) {
            ConsumableOutResponse r = new ConsumableOutResponse();
            BeanUtils.copyProperties(e, r, "id", "itemId", "createdAt");
            r.setId(id(e.getId()));
            r.setItemId(e.getItemId() == null ? "" : String.valueOf(e.getItemId()));
            r.setCreatedAt(e.getCreatedAt() == null ? null : e.getCreatedAt().toString());
            return r;
        }
    }

    @Data
    public static class ConsumableRestockResponse {
        private String id;
        private String no;
        private String itemId;
        private String itemName;
        private Integer qty;
        private String supplier;
        private String operatorName;
        private String remark;
        private String orgCode;
        private String createdAt;

        public static ConsumableRestockResponse from(AssetConsumableRestock e) {
            ConsumableRestockResponse r = new ConsumableRestockResponse();
            BeanUtils.copyProperties(e, r, "id", "itemId", "createdAt");
            r.setId(id(e.getId()));
            r.setItemId(e.getItemId() == null ? "" : String.valueOf(e.getItemId()));
            r.setCreatedAt(e.getCreatedAt() == null ? null : e.getCreatedAt().toString());
            return r;
        }
    }

    @Data
    public static class TransferResponse {
        private String id;
        private String no;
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

        public static TransferResponse from(AssetTransfer e) {
            TransferResponse r = new TransferResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            return r;
        }
    }

    @Data
    public static class CheckResponse {
        private String id;
        private String no;
        private String checkName;
        private String checkDate;
        private String scope;
        private String checker;
        private Integer planCount;
        private Integer actualCount;
        private Integer profitCount;
        private Integer lossCount;
        private String disposeNo;
        private String orgName;
        private String status;
        private String orgCode;
        private String createdAt;
        private String dept;
        /** 财务/业务闭环状态 NONE/PENDING/SUCCESS/FAILED/HISTORICAL */
        private String financeStatus;
        private String financeError;
        private Integer financeRetryCount;
        private String lossTodo;
        private String approvalInstanceId;
        /** 制单人账号ID（字符串下发，前端精确判断撤回入口） */
        private String applicantId;
        private String applicantName;
        private Boolean canDelete;

        public static CheckResponse from(AssetCheck e) {
            CheckResponse r = new CheckResponse();
            BeanUtils.copyProperties(e, r, "id", "approvalInstanceId", "applicantId");
            r.setId(id(e.getId()));
            r.setCreatedAt(dateTime(e));
            r.setApprovalInstanceId(e.getApprovalInstanceId() == null ? null : String.valueOf(e.getApprovalInstanceId()));
            r.setApplicantId(id(e.getApplicantId()));
            r.setApplicantName(e.getChecker());
            return r;
        }
    }

    @Data
    public static class DepreciationResponse {
        private String id;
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
        private String createdAt;
        private String status;
        private String financeStatus;
        private String financeError;
        private Integer financeRetryCount;
        private String approvalInstanceId;
        /** 制单人账号ID（字符串下发，前端精确判断撤回入口） */
        private String applicantId;
        private Boolean canDelete;

        public static DepreciationResponse from(AssetDepreciation e) {
            DepreciationResponse r = new DepreciationResponse();
            BeanUtils.copyProperties(e, r, "id", "approvalInstanceId", "applicantId");
            r.setId(id(e.getId()));
            r.setCreatedAt(dateTime(e));
            r.setApprovalInstanceId(e.getApprovalInstanceId() == null ? null : String.valueOf(e.getApprovalInstanceId()));
            r.setApplicantId(id(e.getApplicantId()));
            return r;
        }
    }

    @Data
    public static class DisposeResponse {
        private String id;
        private String no;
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
        private BigDecimal writeOffAmount;
        private BigDecimal releasedBudget;
        private String voucherNo;
        private String status;
        private String orgCode;
        private String createdAt;
        /** 财务闭环状态 NONE/PENDING/SUCCESS/FAILED/HISTORICAL */
        private String financeStatus;
        private String financeError;
        private Integer financeRetryCount;
        private String writeOffVoucherNo;
        private String clearingVoucherNo;
        private Integer budgetYear;
        private String dept;
        /** 关联审批实例ID（雪花ID字符串化由 BeanUtils + 手动处理） */
        private String approvalInstanceId;
        /** 后端统一计算的删除权限：草稿/编辑中/驳回 + 制单人 */
        private Boolean canDelete;

        public static DisposeResponse from(AssetDispose e) {
            DisposeResponse r = new DisposeResponse();
            BeanUtils.copyProperties(e, r, "id", "approvalInstanceId");
            r.setId(id(e.getId()));
            r.setCreatedAt(dateTime(e));
            r.setApprovalInstanceId(e.getApprovalInstanceId() == null ? null : String.valueOf(e.getApprovalInstanceId()));
            return r;
        }
    }

    @Data
    public static class ReconcileResponse {
        private String id;
        private String period;
        private BigDecimal ledgerTotal;
        private BigDecimal ledgerGross;
        private BigDecimal financeGross;
        private BigDecimal financeWriteOff;
        private BigDecimal clearingNet;
        private BigDecimal diffAmount;
        private String status;
        private String remark;
        private String orgCode;

        public static ReconcileResponse from(AssetReconcile e) {
            ReconcileResponse r = new ReconcileResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            return r;
        }
    }

    private static String id(Long id) {
        return id == null ? "" : String.valueOf(id);
    }

    /** 统一以字符串下发时间，避免前端拿到 LocalDateTime 的数组表示。 */
    private static String dateTime(com.laimengchao.sso.common.BaseEntity e) {
        return e == null || e.getCreatedAt() == null ? "" : e.getCreatedAt().toString();
    }
}
