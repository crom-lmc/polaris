package com.laimengchao.sso.ehr.module.payroll.support;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 发薪财务闭环扫描：每 30 秒处理一批审批通过待财务处理的薪资单（应用内自包含）。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EhrPayrollFinanceJob {

    private final EhrPayrollFinanceService financeService;

    @Scheduled(fixedDelay = 30000, initialDelay = 10000)
    public void run() {
        try {
            int n = financeService.scanAndProcess();
            if (n > 0) log.info("发薪财务闭环扫描本轮处理 {} 单", n);
        } catch (Exception e) {
            log.error("发薪财务闭环扫描异常", e);
        }
    }
}
