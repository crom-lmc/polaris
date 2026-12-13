package com.laimengchao.sso.asset.module.asset.job;

import com.laimengchao.sso.asset.module.asset.service.impl.AssetDisposeFinanceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 报废财务闭环扫描：每 30 秒处理一批审批通过待财务处理的报废单（应用内自包含，不依赖 job 中心）。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssetDisposeFinanceJob {

    private final AssetDisposeFinanceService financeService;

    @Scheduled(fixedDelay = 30000, initialDelay = 10000)
    public void run() {
        try {
            int n = financeService.scanAndProcess();
            if (n > 0) log.info("报废财务闭环扫描本轮处理 {} 单", n);
        } catch (Exception e) {
            log.error("报废财务闭环扫描异常", e);
        }
    }
}
