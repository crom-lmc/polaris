package com.laimengchao.sso.contract.module.contract.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 合同域响应 VO：所有雪花 ID（含外键）统一序列化为字符串。 */
public final class ContractVOs {

    private ContractVOs() {
    }

    @Data
    public static class PartnerVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String code;
        private String name;
        private String subjectType;
        private String role;
        private String type;
        private String creditCode;
        /** 与 contract-client 的 PartnerResponse.taxNo 对齐 */
        private String taxNo;
        private String legalPerson;
        private String registeredCapital;
        private String establishDate;
        private String taxpayerType;
        private String address;
        private String remark;
        private String contact;
        private String phone;
        private String terms;
        private String rating;
        private BigDecimal creditLimit;
        private BigDecimal creditUsed;
        private String status;
        private String bank;
        private String accountName;
        private String bankAccount;
        private Boolean bankMasked;
        private String orgCode;
    }

    /** 物料三级分类树节点：分类独立表，树里只有分类，不挂物料 */
    @Data
    public static class MaterialCategoryVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        @JsonSerialize(using = ToStringSerializer.class)
        private Long parentId;
        private String code;
        private String name;
        /** ENABLED 启用 / DISABLED 停用 */
        private String status;
        private String orgCode;
        /** 直接子分类数 / 直接挂载物料数，供前端禁用删除按钮 */
        private Long childCount;
        private Long materialCount;
        private Boolean canDelete;
        private List<MaterialCategoryVO> children;
    }

    /** 物料：categoryId 指向三级分类；kind/children 仅供内部拼合树兼容使用 */
    @Data
    public static class MaterialVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        /** 所属三级分类 ID */
        @JsonSerialize(using = ToStringSerializer.class)
        private Long categoryId;
        /** 兼容字段：分类节点为父分类 ID，物料节点为所属三级分类 ID */
        @JsonSerialize(using = ToStringSerializer.class)
        private Long parentId;
        private String code;
        private String name;
        /** 所属分类名称：选料搜索结果展示用 */
        private String categoryName;
        /** 兼容字段：CATEGORY / MATERIAL */
        private String kind;
        private String spec;
        private String unit;
        private BigDecimal referencePrice;
        private String orgCode;
        private List<MaterialVO> children;
    }

    @Data
    public static class ProjectVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String code;
        private String name;
        private String type;
        private String orgCode;
        private String teamCode;
        private String costCenterCode;
        private String owner;
        private BigDecimal budgetAmount;
        private String startDate;
        private String endDate;
        private String status;
        private String remark;
        private Integer contractCount;
        private BigDecimal contractAmount;
        private BigDecimal usedAmount;
    }

    @Data
    public static class ContractVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String no;
        private String type;
        private String name;
        private String partnerCode;
        private String partnerName;
        private String projectNo;
        private String projectName;
        private String dept;
        private String owner;
        private String signedDate;
        private String effectiveDate;
        private String endDate;
        /** 质保到期日：质保金节点放行依据 */
        private String warrantyDueDate;
        private String status;
        private String paymentTerms;
        /** 付款节点配置（建合同时配置，比例合计 100%） */
        private List<PaymentTermVO> paymentTermList;
        /** 合同标的 */
        private String subject;
        /** 备注（非必填，200 字） */
        private String note;
        /** 来源 DIRECT / FROM_PLAN */
        private String contractSource;
        /** 来源采购计划号（FROM_PLAN 时带入） */
        private String planNo;
        private String orgCode;
        private BigDecimal amount;
        private BigDecimal paidAmount;
        private BigDecimal inFlightAmount;
        private BigDecimal pendingAmount;
        private BigDecimal progress;
        private Integer itemCount;
        /** 清单是否全部验收完成（派生：全部行 deliveredQty >= qty），前端据此隐藏「验收」入口 */
        private Boolean acceptanceDone;
        /** 清单是否全部签收完成（派生：全部行 signedQty >= qty），前端据此隐藏「签收」入口 */
        private Boolean signDone;
        /** 是否存在可验收行（派生：任一行 signedQty > 0 或存量 deliveredQty > 0），前端据此显示「验收」入口；按行签收后即可单独验收该行 */
        private Boolean acceptReady;
        private Integer planCount;
        private Integer changeCount;
        /** 附件 file_id 列表，顺序与 attachmentUrls 一致 */
        private List<String> fileIds;
        /** 附件只读预览 URL（统一文件服务临时签名） */
        private List<String> attachmentUrls;
        /** 当前登录人是否可删除该单：状态允许（草稿/驳回）+ 是制单人，前端据此显示删除按钮 */
        private Boolean canDelete;
    }

    @Data
    public static class ChangeLogVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String no;
        private String changeType;
        private String beforeValue;
        private String afterValue;
        private String reason;
        private String operator;
        private String createdAt;
    }

    @Data
    public static class ItemVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String contractNo;
        private Integer lineNo;
        /** 与 contract-client 的 ContractItemResponse.code 对齐 */
        private String code;
        private String materialCode;
        private String materialName;
        private String spec;
        private String unit;
        private BigDecimal qty;
        private BigDecimal price;
        private BigDecimal amount;
        /** 已签收数量（到货款放行依据） */
        private BigDecimal signedQty;
        private BigDecimal deliveredQty;
        private String remark;
        private String orgCode;
    }

    /** 合同付款节点：比例合计 100%，验收款必有 */
    @Data
    public static class PaymentTermVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String contractNo;
        /** PREPAY / GOODS / ACCEPT / WARRANTY */
        private String stage;
        private BigDecimal ratio;
        /** 合同额 × 比例，建节点时锁定 */
        private BigDecimal amount;
        /** 该节点已申请金额（非 REJECTED） */
        private BigDecimal appliedAmount;
        /** 可申请余额 = amount - appliedAmount */
        private BigDecimal availableAmount;
        private String dueDate;
        private String remark;
        private String orgCode;
    }

    @Data
    public static class PaymentPlanVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        /** 单号：FK 付款申请 / SK 收款计划 */
        private String no;
        /** PURCHASE=付款计划 / SALES=收款计划 */
        private String direction;
        private String contractNo;
        private String contractName;
        private String stage;
        /** 引用的付款节点 ID（雪花 ID 按 String 下发） */
        private String termId;
        private String termName;
        /** GOODS 阶段所选清单行 ID（逗号分隔） */
        private String itemIds;
        private String warrantyDueDate;
        private String dueDate;
        private BigDecimal amount;
        /** 财务已回写的入账金额（同一付款申请可分批建单） */
        private BigDecimal settledAmount;
        /** 付款事由 */
        private String summary;
        private String sourceDocNo;
        /** 关联凭证号（财务域过账回写） */
        private String voucherNo;
        private String status;
        private String orgCode;
        /** 合同与验收凭证 file_id 列表 */
        private java.util.List<String> fileIds;
        /** 合同与验收凭证只读预览 URL */
        private java.util.List<String> attachmentUrls;
        /** 是否临近到期（到期日前 N 天内，N 取埋点 contract.payment.remind-days） */
        private boolean dueSoon;
        /** 是否已逾期且未付款 */
        private boolean overdue;
        /** 提醒天数，随 VO 下发便于前端展示口径 */
        private int remindDays;
        /** 当前登录人是否可删除该单：状态允许（待申请/驳回）+ 是制单人，前端据此显示删除按钮 */
        private Boolean canDelete;
    }

    /** 收付款计划顶部统计：与列表同筛选 + 数据范围全量聚合，与分页无关 */
    @Data
    public static class PaymentPlanStatsVO {
        private long total;
        private BigDecimal amount;
        private long pending;
        private long applied;
    }

    /** 财务手工建应付单的付款申请候选（已审批待付），字段与 contract-client.PaymentPlanOptionResponse 对齐 */
    @Data
    public static class PaymentPlanOptionVO {
        private String no;
        private String contractNo;
        private String stage;
        private BigDecimal amount;
        private String dueDate;
        private String status;
    }

    /** 付款计划发起审批后的只读审批信息（复用 settings 审批中心，雪花 ID 按 String 下发） */
    @Data
    public static class ApprovalInfoVO {
        private String id;
        private String bizType;
        private String bizNo;
        private String title;
        /** 0 进行中 1 已通过 2 已驳回 3 已撤回 4 已终止 */
        private Integer status;
        private String statusName;
        private String applicantName;
        private String createdAt;
        private String finishedAt;
        private java.util.List<ApprovalTaskVO> tasks;

        @Data
        public static class ApprovalTaskVO {
            private String id;
            private Integer stepSeq;
            private String stepName;
            private String nodeName;
            private String approverName;
            private Integer status;
            private String statusName;
            private String opinion;
            private String actedAt;
        }
    }

    @Data
    public static class PurchasePlanVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String no;
        private String title;
        private String dept;
        private String applicant;
        /** 计划日期（设计稿 date） */
        private String date;
        private String needDate;
        private String status;
        private String contractNo;
        private String orgCode;
        private BigDecimal amount;
        private Integer itemCount;
        private List<PurchasePlanItemVO> items;
        /** 附件 file_id 列表，顺序与 attachmentUrls 一致 */
        private List<String> fileIds;
        /** 附件只读预览 URL（统一文件服务临时签名） */
        private List<String> attachmentUrls;
        /** 当前登录人是否可删除该单：状态允许（草稿/驳回）+ 是制单人，前端据此显示删除按钮 */
        private Boolean canDelete;
    }

    /** 采购计划概览统计：按当前筛选条件 + 数据范围全量聚合，不取分页后的当前页 */
    @Data
    public static class PurchasePlanSummaryVO {
        private long total;
        private BigDecimal amount;
        private long pending;
        private long converted;
    }

    /** 发起采购计划的默认申请人/需求部门：服务端按当前账号从 EHR 反查，避免前端雪花 ID 丢精度 */
    @Data
    public static class PurchasePlanProfileVO {
        private String applicant;
        private String dept;
        /** 当前登录人所在部门组织编码：新建/编辑单据 org_code 的服务端权威来源 */
        private String orgCode;
    }

    @Data
    public static class PurchasePlanItemVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String planNo;
        private String materialCode;
        private String materialName;
        private String spec;
        private String unit;
        private BigDecimal qty;
        private BigDecimal price;
        private BigDecimal amount;
    }

    /** 跨服务验收单选择项：合同域一次组装验收单 + 合同往来单位 + 物料档案 */
    @Data
    public static class AcceptanceOptionVO {
        private String no;
        private String contractNo;
        private String supplierName;
        private String itemName;
        private String spec;
        private String unit;
        private BigDecimal qty;
        /** 本批验收到货金额 = 验收数量 × 合同清单单价 */
        private BigDecimal amount;
        private String date;
        /** 物料一级分类编码：06 硬件设备类可入库 */
        private String categoryCode;
        /** 物料一级分类名称，供下游弹窗标记 */
        private String categoryName;
        /** 是否可作为固定资产入库 */
        private boolean inboundEligible;
        /** 入库属性标签：资产类·可入库 / 耗材服务·不入库 */
        private String inboundLabel;
    }

    @Data
    public static class AcceptanceVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String no;
        private String contractNo;
        @JsonSerialize(using = ToStringSerializer.class)
        private Long itemId;
        private String materialCode;
        private BigDecimal qty;
        private String date;
        /** 客户验收单号（销售，选填） */
        private String customerNo;
        private String result;
        private String status;
        /** 推送生成的应收单号（销售，非空即已推） */
        private String arNo;
        /** 推应收失败原因（销售，供重试） */
        private String arError;
        /** 过账凭证号（财务域回写） */
        private String voucherNo;
        private String orgCode;
        /** 验收凭证 file_id 列表，顺序与 attachmentUrls 一致 */
        private List<String> fileIds;
        /** 验收凭证只读预览 URL（统一文件服务临时签名） */
        private List<String> attachmentUrls;
    }

    /** 到货签收单：到货款放行依据，与验收单独立 */
    @Data
    public static class SignVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String no;
        private String contractNo;
        @JsonSerialize(using = ToStringSerializer.class)
        private Long itemId;
        private String materialCode;
        private BigDecimal qty;
        private String date;
        private String signer;
        private String remark;
        private String status;
        private String orgCode;
        private List<String> fileIds;
        private List<String> attachmentUrls;
    }

    /** 项目可选清单（供合同侧下拉与可用性校验） */
    @Data
    public static class ProjectOptionVO {
        private String code;
        private String name;
        private String type;
        private String orgCode;
        private String status;
        private BigDecimal budgetAmount;
    }

    /** 项目可用性校验结果 */
    @Data
    public static class ProjectUsableVO {
        private String code;
        private boolean usable;
        private String reason;
    }

    /** 合同执行进度统计 */
    @Data
    public static class ContractStatsVO {
        private long total;
        private BigDecimal amount;
        private BigDecimal paidAmount;
        private BigDecimal inFlightAmount;
        private BigDecimal pendingAmount;
    }

    /** 供应商黑名单：雪花 ID 全部按 String 下发，日期为 YYYY-MM-DD，endDate 空表示永久 */
    @Data
    public static class PartnerBlacklistVO {
        @JsonSerialize(using = ToStringSerializer.class)
        private Long id;
        private String no;
        private String partnerCode;
        private String partnerName;
        private String reason;
        private Boolean permanent;
        private String startDate;
        private String endDate;
        /** DRAFT/PENDING/ACTIVE/REJECTED/RELEASING/RELEASED */
        private String status;
        private String dept;
        private String orgCode;
        private String applicantName;
        private String releaseReason;
        private String releasedAt;
        /** 单据创建时间，前端按 YYYY-MM-DD HH:mm 展示 */
        private String createdAt;
        private List<String> fileIds;
        private List<String> attachmentUrls;
        /** 拉黑时引用该供应商的执行中/已生效合同数，仅作审批提示，不阻断申请 */
        private Integer activeContractCount;
    }
}
