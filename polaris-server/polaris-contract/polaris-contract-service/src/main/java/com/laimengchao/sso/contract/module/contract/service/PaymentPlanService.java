package com.laimengchao.sso.contract.module.contract.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.entity.ContractPaymentPlan;
import com.laimengchao.sso.contract.module.contract.vo.ContractVOs;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface PaymentPlanService {

    /**
     * 合同下收付款计划。direction 传 PURCHASE/SALES 时只返回对应方向；
     * 不传时不过滤（合同详情内嵌只读编辑器沿用原行为）。
     */
    List<ContractVOs.PaymentPlanVO> list(String contractNo, String direction);

    /** 收付款计划全局分页：方向由菜单固定，from/to 按创建日期过滤，清空表示不限 */
    PageResult<ContractVOs.PaymentPlanVO> page(String direction, String contractNo, String status,
                                               String keyword, LocalDate from, LocalDate to, int page, int size);

    /** 顶部统计：与列表同筛选 + 数据范围全量聚合，与分页无关 */
    ContractVOs.PaymentPlanStatsVO stats(String direction, String contractNo, String status,
                                         String keyword, LocalDate from, LocalDate to);

    /** 财务手工建应付单用：合同下已审批待付的付款申请候选，按显式账号解析数据范围 */
    List<ContractVOs.PaymentPlanOptionVO> payableOptions(String contractNo, Long accountId);

    /** 财务手工建应收单用：销售合同下已审批待收的收款计划候选，按显式账号解析数据范围 */
    List<ContractVOs.PaymentPlanOptionVO> receivableOptions(String contractNo, Long accountId);

    /** 合同下已被付款申请占用的清单行 ID（非 REJECTED，排除自身）；雪花 ID 以 String 下发 */
    List<String> appliedItemIds(String contractNo, Long excludePlanId);

    ContractVOs.PaymentPlanVO detail(Long id);

    ContractPaymentPlan require(Long id);

    ContractVOs.PaymentPlanVO save(String contractNo, ContractRequests.PaymentPlanSaveRequest req);

    void update(Long id, ContractRequests.PaymentPlanSaveRequest req);

    void delete(Long id);

    /**
     * 发起付款申请：置 PENDING 并进审批中心；终审通过后由回调推进 APPROVED。
     * sourceDocNo 由财务域建应付/付款单后回写，合同域不自造 YS/FK 单号。
     */
    ContractVOs.PaymentPlanVO apply(Long id, ContractRequests.PaymentApplyRequest req);

    /** 审批中心终审回调：通过 PENDING→APPROVED，驳回/撤回/终止 PENDING→REJECTED（幂等） */
    boolean handleApprovalResult(String bizId, Boolean approved, Integer result);

    /** 付款计划发起审批后的只读审批信息（复用 settings 审批中心；未发起返回 null） */
    ContractVOs.ApprovalInfoVO approvalInfo(Long id);

    /** 财务域回写来源单据号、凭证号与状态（internal token 准入） */
    ContractVOs.PaymentPlanVO writeBack(Long id, String sourceDocNo, String voucherNo, String status);

    /**
     * 财务域按 FK 单号回写入账金额与状态；同一付款申请分批建单时累计未达申请金额只更新金额、不改状态。
     */
    ContractVOs.PaymentPlanVO writeBackByNo(String no, String sourceDocNo, String voucherNo,
                                            String status, BigDecimal settledAmount);

}
