package com.laimengchao.sso.asset.module.asset.job;

import com.laimengchao.sso.asset.module.asset.service.impl.AssetCheckFinanceService;
import com.laimengchao.sso.asset.module.asset.service.impl.AssetDepreciationFinanceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 盘点业务闭环 + 折旧凭证闭环扫描：每 30 秒处理一批（应用内自包含，不依赖 job 中心）。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssetCheckDepreciationLoopJob {

    private final AssetCheckFinanceService checkService;
    private final AssetDepreciationFinanceService depreciationService;

    @Scheduled(fixedDelay = 30000, initialDelay = 15000)
    public void run() {
        try {
            int c = checkService.scanAndProcess();
            int d = depreciationService.scanAndProcess();
            if (c > 0 || d > 0) log.info("盘点/折旧闭环扫描本轮处理 盘点={} 折旧={}", c, d);
        } catch (Exception e) {
            log.error("盘点/折旧闭环扫描异常", e);
        }
    }
}
