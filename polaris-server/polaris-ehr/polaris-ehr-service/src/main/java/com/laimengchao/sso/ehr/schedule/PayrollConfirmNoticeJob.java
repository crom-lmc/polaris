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
 * 每月 11 号 09:00 给员工发「确认上月薪资」待办（核算单 10 号起才可生成）。
 * <p>
 * 扫描目标期间（默认上月）已进入财务/发放环节的薪资单明细，逐人发送站内待办，
 * 深链 /payroll-self?period=YYYY-MM&amp;no=PAY-...，员工点开即可查看并确认本人薪资。
 * 待办提示 13 号 18:00 前未确认将自动确认。
 * <p>
 * 触发由调度中心注册（cron 0 0 9 11 * ?），支持 ctx.param("period") 手动补发。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayrollConfirmNoticeJob implements JobHandler {

    private final PayrollConfirmService confirmService;

    @Override
    public String name() {
        return "payrollConfirmNotice";
    }

    @Override
    public JobResult execute(JobContext ctx) {
        String period = resolvePeriod(ctx);
        int sent = confirmService.sendNotices(period);
        log.info("薪资确认待办发送完成 period={} 发送={} 人", period, sent);
        return JobResult.ok("期间=" + period + " 发送确认待办 " + sent + " 人");
    }

    private String resolvePeriod(JobContext ctx) {
        String param = ctx.param("period");
        if (param != null && !param.isBlank()) return param.trim();
        return YearMonth.now().minusMonths(1).toString();
    }
}
