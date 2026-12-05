package com.laimengchao.sso.finance.module.finance.service;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.contract.client.dto.PaymentPlanOptionResponse;
import com.laimengchao.sso.finance.module.finance.dto.FinanceRequests;
import com.laimengchao.sso.finance.module.finance.vo.FinanceVOs;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ArApService {

    R.Page<FinanceVOs.ArApVO> page(String type, String status, String keyword, String contractNo, LocalDate from, LocalDate to,
                                   Integer ageMin, Integer ageMax, int page, int size);

    /** 统计卡：按当前筛选条件在 SQL 侧聚合应收/应付余额、逾期与笔数 */
    FinanceVOs.ArApStatsVO stats(String type, String status, String keyword, String contractNo, LocalDate from, LocalDate to,
                                  Integer ageMin, Integer ageMax);

    FinanceVOs.ArApVO detail(Long id);

    FinanceVOs.ArApVO create(FinanceRequests.ArApSaveRequest req);

    /** 手工建单：除摘要外全部必填；内部自动建单走宽松的 create */
    FinanceVOs.ArApVO create(FinanceRequests.ArApSaveRequest req, boolean strict);

    /** 合同下已审批待付、且尚未建满应付单的付款申请候选（含已建/剩余金额） */
    List<PaymentPlanOptionResponse> payableOptions(String contractNo);

    /** 销售合同下已审批待收、且尚未建满应收单的收款计划候选（含已建/剩余金额） */
    List<PaymentPlanOptionResponse> receivableOptions(String contractNo);

    /** 该计划单号已建单据金额合计（FK 付款申请 / SK 收款计划，按剩余额度防重复建单） */
    BigDecimal paymentPlanCreatedAmount(String paymentPlanNo);

    /** 编辑草稿 / 已驳回的手工应收应付单；审批中、已通过及之后的单据不可改 */
    FinanceVOs.ArApVO update(Long id, FinanceRequests.ArApSaveRequest req);

    /** 提交审批：草稿 / 已驳回 → 待审批，按金额档位发起审批中心实例 */
    void submit(Long id);

    /** 审批中心终审回调：通过 → 已通过；撤回 → 草稿；驳回 / 终止 → 已驳回 */
    boolean handleApprovalResult(String bizId, Boolean approved, Integer result);

    /** 审批信息反查：双 bizType 取雪花 ID 最大的实例，未发起返回 null */
    FinanceVOs.ApprovalInfoVO approvalInfo(Long id);

    void approve(Long id);

    void post(Long id);

    /**
     * 核销：FIFO 按日期从早到晚冲抵同单位未核销单据；MANUAL 指定目标单号。
     * 全部核销完的单据状态置 PAID，不再计入往来余额与账龄。
     */
    void writeOff(Long id, FinanceRequests.WriteOffRequest req);

    /** 跨服核销入口：按单号定位后复用同一套核销规则 */
    void writeOffByNo(String no, FinanceRequests.WriteOffRequest req);

    /**
     * 销售合同验收推应收：先读合同域验收单（读失败按默认值兜底），
     * 验收不合格直接拒绝；请求参数优先，缺失部分用验收单补齐。
     */
    FinanceVOs.ArApVO createFromAcceptance(FinanceRequests.AcceptanceArRequest req);

    /** 应收账龄：埋点 finance.aging.buckets 定义分档并自动追加开放式超期档，按当前筛选条件全量聚合 */
    List<FinanceVOs.AgingBucketVO> aging(String type, String status, String keyword, String contractNo, LocalDate from, LocalDate to);

    /** 合同域按合同号查应付单（系统间调用，不经用户数据范围） */
    List<FinanceVOs.ArApVO> payablesByContract(String contractNo);

    void delete(Long id);
}
