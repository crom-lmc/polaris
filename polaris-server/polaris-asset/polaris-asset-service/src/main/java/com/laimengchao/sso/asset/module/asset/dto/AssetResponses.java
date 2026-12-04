package com.laimengchao.sso.asset.module.asset.dto;

import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetCheck;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumable;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableOut;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.entity.AssetInbound;
import com.laimengchao.sso.asset.module.asset.entity.AssetReconcile;
import com.laimengchao.sso.asset.module.asset.entity.AssetRepair;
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

        public static CardResponse from(AssetCard e) {
            CardResponse r = new CardResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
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

        public static InboundResponse from(AssetInbound e) {
            InboundResponse r = new InboundResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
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
        private String returnDate;
        private String status;
        private String orgCode;

        public static UseResponse from(AssetUse e) {
            UseResponse r = new UseResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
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

        public static ConsumableOutResponse from(AssetConsumableOut e) {
            ConsumableOutResponse r = new ConsumableOutResponse();
            BeanUtils.copyProperties(e, r, "id", "itemId");
            r.setId(id(e.getId()));
            r.setItemId(e.getItemId() == null ? "" : String.valueOf(e.getItemId()));
            return r;
        }
    }

    @Data
    public static class TransferResponse {
        private String id;
        private String no;
        private String cardNo;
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
    public static class RepairResponse {
        private String id;
        private String no;
        private String cardNo;
        private String approvalInstanceId;
        private String fault;
        private String vendor;
        private BigDecimal amount;
        private String status;
        private String orgCode;

        public static RepairResponse from(AssetRepair e) {
            RepairResponse r = new RepairResponse();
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
        private String status;
        private String orgCode;

        public static CheckResponse from(AssetCheck e) {
            CheckResponse r = new CheckResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            return r;
        }
    }

    @Data
    public static class DepreciationResponse {
        private String id;
        private String cardNo;
        private String period;
        private BigDecimal amount;
        private String voucherNo;
        private String orgCode;

        public static DepreciationResponse from(AssetDepreciation e) {
            DepreciationResponse r = new DepreciationResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
            return r;
        }
    }

    @Data
    public static class DisposeResponse {
        private String id;
        private String no;
        private String cardNo;
        private String sourceCheckNo;
        private String method;
        private BigDecimal amount;
        private BigDecimal writeOffAmount;
        private BigDecimal releasedBudget;
        private String voucherNo;
        private String status;
        private String orgCode;

        public static DisposeResponse from(AssetDispose e) {
            DisposeResponse r = new DisposeResponse();
            BeanUtils.copyProperties(e, r, "id");
            r.setId(id(e.getId()));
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
}
