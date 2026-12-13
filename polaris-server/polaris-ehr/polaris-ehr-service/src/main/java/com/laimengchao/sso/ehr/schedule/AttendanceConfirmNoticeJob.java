package com.laimengchao.sso.ehr.schedule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceMonth;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceMonthMapper;
import com.laimengchao.sso.ehr.module.attendance.support.AttendanceConfirmCodes;
import com.laimengchao.sso.ehr.module.employee.constant.EmployeeStatus;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.job.client.dto.JobResult;
import com.laimengchao.sso.job.client.handler.JobContext;
import com.laimengchao.sso.job.client.handler.JobHandler;
import com.laimengchao.sso.settings.client.api.NoticeApi;
import com.laimengchao.sso.settings.client.dto.NoticeSendRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 每月 1 号给每个员工发一条「确认上月考勤」待办。
 * <p>
 * 待办点击直达 EHR 考勤页「只看自己」确认入口（?tab=monthly&amp;mine=1），
 * 员工无需「员工考勤汇总」管理权限即可确认本人考勤；确认后该待办自动置读。
 * 待办内容明确提示：每月 3 号 12:00 前未确认将自动确认。
 * <p>
 * 触发由调度中心配置（cron 0 0 9 1 * ?，每月 1 号 09:00）。
 * 支持 ctx.param("month") 手动指定月份，便于补发。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AttendanceConfirmNoticeJob implements JobHandler {

    private final EmployeeMapper employeeMapper;
    private final AttendanceMonthMapper monthMapper;
    private final NoticeApi noticeApi;

    @Value("${ehr.web-base-url:http://127.0.0.1:5179}")
    private String webBaseUrl;

    @Override
    public String name() {
        return "attendanceConfirmNotice";
    }

    @Override
    public JobResult execute(JobContext ctx) {
        YearMonth target = resolveTargetMonth(ctx);
        String month = target.toString();

        List<Employee> employees = employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                .in(Employee::getStatus, EmployeeStatus.PROBATION.getCode(), EmployeeStatus.ACTIVE.getCode())
                .isNotNull(Employee::getAccountId));
        if (employees.isEmpty()) {
            return JobResult.ok("月份=" + month + " 无在职员工，跳过");
        }

        // 已确认的员工不再发待办（补跑幂等）
        Set<Long> confirmed = new HashSet<>();
        for (AttendanceMonth row : monthMapper.selectList(new LambdaQueryWrapper<AttendanceMonth>()
                .eq(AttendanceMonth::getMonth, month)
                .eq(AttendanceMonth::getConfirmed, 1))) {
            confirmed.add(row.getEmployeeId());
        }

        String link = link(month);
        int sent = 0;
        int skipped = 0;
        for (Employee emp : employees) {
            if (confirmed.contains(emp.getId())) {
                skipped++;
                continue;
            }
            try {
                NoticeSendRequest dto = new NoticeSendRequest();
                dto.setRuleCode(AttendanceConfirmCodes.RULE_CODE);
                dto.setChannel(1); // 强制站内「待办」
                dto.setAccountId(emp.getAccountId());
                dto.setBizType(AttendanceConfirmCodes.BIZ_TYPE);
                dto.setBizId(AttendanceConfirmCodes.bizId(emp.getId(), month));
                dto.setBizNo(month);
                dto.setApplicantName("人事中心");
                dto.setModule("人事中心");
                dto.setTitle("待办：确认 " + month + " 月度考勤");
                dto.setContent("请确认 " + month + " 月度考勤。每月 3 号 12:00 前未确认的，系统将自动确认。点击本待办可直接查看并确认本人考勤。");
                dto.setLink(link);
                dto.setVars(Map.of("month", month, "deadline", "每月 3 号 12:00"));
                var res = noticeApi.send(dto);
                if (res != null && res.ok()) {
                    sent++;
                }
            } catch (Exception e) {
                log.error("考勤确认待办发送失败 employeeId={} month={}", emp.getId(), month, e);
            }
        }
        log.info("考勤确认待办发送完成 month={} 发送={} 跳过已确认={}", month, sent, skipped);
        return JobResult.ok("月份=" + month + " 发送 " + sent + " 人，跳过已确认 " + skipped + " 人");
    }

    private YearMonth resolveTargetMonth(JobContext ctx) {
        String param = ctx.param("month");
        if (param != null && !param.isBlank()) {
            return YearMonth.parse(param.trim());
        }
        return YearMonth.now().minusMonths(1);
    }

    private String link(String month) {
        String base = webBaseUrl == null ? "" : webBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/attendance?tab=monthly&mine=1&month=" + month;
    }
}
