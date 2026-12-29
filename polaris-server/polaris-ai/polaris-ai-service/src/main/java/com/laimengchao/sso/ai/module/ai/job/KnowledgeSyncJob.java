package com.laimengchao.sso.ai.module.ai.job;

import com.laimengchao.sso.ai.module.ai.service.KnowledgeSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 知识同步调度：wiki / CMS 30 分钟增量，制度文件每日 08:00，业务库只读摘要每日 06:00。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeSyncJob {

    private final KnowledgeSyncService syncService;

    @Scheduled(cron = "0 0/30 * * * ?")
    public void syncWiki() {
        run("wiki");
    }

    @Scheduled(cron = "0 5/30 * * * ?")
    public void syncCms() {
        run("cms");
    }

    @Scheduled(cron = "0 0 8 * * ?")
    public void syncPolicy() {
        run("policy");
    }

    @Scheduled(cron = "0 0 6 * * ?")
    public void syncSummary() {
        run("summary");
    }

    private void run(String key) {
        try {
            syncService.sync(key, "SCHEDULE");
        } catch (Exception e) {
            log.warn("定时知识同步异常：source={} err={}", key, e.getMessage());
        }
    }
}
