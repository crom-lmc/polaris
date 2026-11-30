package com.laimengchao.sso.contract.schedule;

import com.laimengchao.sso.contract.module.contract.service.PartnerBlacklistService;
import com.laimengchao.sso.job.client.dto.JobResult;
import com.laimengchao.sso.job.client.handler.JobContext;
import com.laimengchao.sso.job.client.handler.JobHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 按日期拉黑的供应商到期自动解除：由 polaris-job 调度中心派发（cron 0 5 1 * * ?），
 * 把 end_date 已过的 ACTIVE 记录归档为 RELEASED。拦截查询本身也按日期动态判断，作为调度未跑时的双保险。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BlacklistExpireJob implements JobHandler {

    private final PartnerBlacklistService partnerBlacklistService;

    @Override
    public String name() {
        return "contractBlacklistExpire";
    }

    @Override
    public JobResult execute(JobContext ctx) {
        int expired = partnerBlacklistService.expireByDate();
        if (expired > 0) {
            log.info("黑名单到期自动解除 {} 条", expired);
        }
        return JobResult.ok("到期解除 " + expired + " 条");
    }
}
