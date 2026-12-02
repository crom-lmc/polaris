package com.laimengchao.sso.contract.client.api;

import com.laimengchao.sso.contract.client.config.ContractFeignConfig;
import com.laimengchao.sso.contract.client.dto.ContractResponse;
import com.laimengchao.sso.contract.client.dto.PaymentPlanOptionResponse;
import com.laimengchao.sso.contract.client.dto.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.util.List;

/**
 * 合同台账内部接口，直连 contract-service，不经网关。
 * <p>金额类字段供财务域做预算占用 / 付款在途校验，调用方必须显式判空解包。
 */
@FeignClient(
        name = "contract",
        contextId = "contract-contract-client",
        url = "${contract.client.base-url:${CONTRACT_URL:http://127.0.0.1:9015}}",
        configuration = ContractFeignConfig.class)
public interface ContractApi {

    /** 按合同编号查询；无数据时 data 为 null */
    @GetMapping("/internal/contract/contracts/{no}")
    R<ContractResponse> getByNo(@PathVariable("no") String no);

    /** 按类型 / 状态 / 所属项目筛选合同 */
    @GetMapping("/internal/contract/contracts")
    R<List<ContractResponse>> list(@RequestParam(value = "type", required = false) String type,
                              @RequestParam(value = "status", required = false) String status,
                              @RequestParam(value = "projectNo", required = false) String projectNo);

    /**
     * 跨服务合同下拉：internal Feign 无登录上下文，显式传账号由合同域按该账号的数据范围过滤。
     * 账号为空时返回空集，不绕过数据权限。
     */
    @GetMapping("/internal/contract/contract-options")
    R<List<ContractResponse>> options(@RequestParam(value = "accountId", required = false) Long accountId);

    /** 合同下已审批待付的付款申请候选：财务手工建应付单按单笔关联，显式传账号解析数据范围 */
    @GetMapping("/internal/contract/payment-plans/payable-options")
    R<List<PaymentPlanOptionResponse>> payableOptions(@RequestParam("contractNo") String contractNo,
                                                 @RequestParam(value = "accountId", required = false) Long accountId);

    /** 销售合同下已审批待收的收款计划候选：财务手工建应收单按单笔关联，显式传账号解析数据范围 */
    @GetMapping("/internal/contract/payment-plans/receivable-options")
    R<List<PaymentPlanOptionResponse>> receivableOptions(@RequestParam("contractNo") String contractNo,
                                                    @RequestParam(value = "accountId", required = false) Long accountId);

    /**
     * 财务应付单过账 / 核销后回写付款申请：按 FK 单号定位，settledAmount 为该 FK 单累计已入账金额。
     * 累计未达申请金额时保留原状态，只更新已结算金额；达到后推进 POSTED / PAID。
     */
    @PostMapping("/internal/contract/payment-plans/by-no/{no}/writeback")
    R<Void> writeBackByNo(@PathVariable("no") String no,
                          @RequestParam(value = "sourceDocNo", required = false) String sourceDocNo,
                          @RequestParam(value = "voucherNo", required = false) String voucherNo,
                          @RequestParam(value = "status", required = false) String status,
                          @RequestParam(value = "settledAmount", required = false) BigDecimal settledAmount);

    /**
     * 销售合同应收核销完成回调：财务域在该合同全部应收单结清后投递，触发合同 EXECUTING→COMPLETED。
     * 幂等；条件不满足（清单未全验收 / 有验收单未推应收）时合同侧静默跳过。
     */
    @PostMapping("/internal/contract/contracts/{no}/ar-settled")
    R<Void> arSettled(@PathVariable("no") String no);
}
