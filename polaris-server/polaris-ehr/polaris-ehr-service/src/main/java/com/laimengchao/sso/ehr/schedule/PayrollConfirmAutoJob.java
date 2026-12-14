package com.laimengchao.sso.ehr.schedule;

import com.laimengchao.sso.ehr.module.payroll.support.PayrollConfirmService;
import com.laimengchao.sso.job.client.dto.JobResult;
import com.laimengchao.sso.job.client.handler.JobContext;
import com.laimengchao.sso.job.client.handler.JobHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.YearMonth;

/**
 * 每月 13 号 18:00 自动确认上月仍未确认的薪资，并置读对应确认待办。
 * <p>
 * 只处理 confirm_status=PENDING 的明细；员工已手工确认的不会被覆盖（幂等）。
 * 触发由调度中心注册（cron 0 0 18 13 * ?），支持 ctx.param("period") 手动补跑。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayrollConfirmAutoJob implements JobHandler {

    private final PayrollConfirmService confirmService;

    @Override
    public String name() {
        return "payrollConfirmAuto";
    }

    @Override
    public JobResult execute(JobContext ctx) {
        String period = resolvePeriod(ctx);
        int auto = confirmService.autoConfirm(period);
        log.info("薪资自动确认完成 period={} 自动确认={} 人", period, auto);
        return JobResult.ok("期间=" + period + " 自动确认 " + auto + " 人");
    }

    private String resolvePeriod(JobContext ctx) {
        String param = ctx.param("period");
        if (param != null && !param.isBlank()) return param.trim();
        return YearMonth.now().minusMonths(1).toString();
    }
}
