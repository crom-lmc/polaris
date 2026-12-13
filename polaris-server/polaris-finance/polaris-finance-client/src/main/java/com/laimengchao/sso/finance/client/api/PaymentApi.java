package com.laimengchao.sso.finance.client.api;

import com.laimengchao.sso.finance.client.config.FinanceFeignConfig;
import com.laimengchao.sso.finance.client.dto.PaymentResponse;
import com.laimengchao.sso.finance.client.dto.PayrollPaymentRequest;
import com.laimengchao.sso.finance.client.dto.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 付款单内部接口，直连 finance-service，不经网关。
 */
@FeignClient(
        name = "finance",
        contextId = "finance-payment-client",
        url = "${finance.client.base-url:${FINANCE_URL:http://127.0.0.1:9014}}",
        configuration = FinanceFeignConfig.class)
public interface PaymentApi {

    /** 发薪付款：按 sourceDocNo（薪资单号）幂等创建付款单 */
    @PostMapping("/internal/finance/payments/payroll")
    R<PaymentResponse> createPayroll(@RequestBody PayrollPaymentRequest request);

    /** 按来源单据号查付款单（幂等/回显；无数据 data 为 null） */
    @GetMapping("/internal/finance/payments/by-source")
    R<PaymentResponse> bySource(@RequestParam("sourceDocNo") String sourceDocNo);
}
