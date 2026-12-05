package com.laimengchao.sso.contract.client.api;

import com.laimengchao.sso.contract.client.config.ContractFeignConfig;
import com.laimengchao.sso.contract.client.dto.AcceptanceOptionResponse;
import com.laimengchao.sso.contract.client.dto.AcceptanceResponse;
import com.laimengchao.sso.contract.client.dto.PageResult;
import com.laimengchao.sso.contract.client.dto.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 验收单内部接口，直连 contract-service，不经网关。
 */
@FeignClient(
        name = "contract",
        contextId = "contract-acceptance-client",
        url = "${contract.client.base-url:${CONTRACT_URL:http://127.0.0.1:9015}}",
        configuration = ContractFeignConfig.class)
public interface AcceptanceApi {

    /**
     * 验收单选项分页列表：资产入库等下游按单号/合同号/物料名/供应商名搜索时复用，数据范围由合同侧收口。
     * internal Feign 不携带 X-Account-Id，必须显式传账号，由合同侧按该账号解析数据范围（无账号则 fail-closed 空集）。
     * page/size/keyword 均有默认值，旧调用方不传也能拿到第一页。
     */
    @GetMapping("/internal/contract/acceptances")
    R<PageResult<AcceptanceOptionResponse>> list(
            @RequestParam(value = "accountId", required = false) Long accountId,
            @RequestParam(value = "page", defaultValue = "1") long page,
            @RequestParam(value = "size", defaultValue = "20") long size,
            @RequestParam(value = "keyword", required = false) String keyword);

    /** 按验收单号查询；无数据时 data 为 null */
    @GetMapping("/internal/contract/acceptances/{no}")
    R<AcceptanceResponse> getByNo(@PathVariable("no") String no);

    /** 验收单过账（幂等） */
    @PostMapping("/internal/contract/acceptances/{no}/posted")
    R<Void> posted(@PathVariable("no") String no);
}
