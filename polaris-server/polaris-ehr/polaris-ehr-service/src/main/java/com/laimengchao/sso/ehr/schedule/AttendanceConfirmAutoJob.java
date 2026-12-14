package com.laimengchao.sso.ehr.schedule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceMonth;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceMonthMapper;
import com.laimengchao.sso.ehr.module.attendance.service.AttendanceService;
import com.laimengchao.sso.ehr.module.attendance.support.AttendanceConfirmCodes;
import com.laimengchao.sso.ehr.module.employee.constant.EmployeeStatus;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.job.client.dto.JobResult;
import com.laimengchao.sso.job.client.handler.JobContext;
import com.laimengchao.sso.job.client.handler.JobHandler;
import com.laimengchao.sso.settings.client.api.NoticeApi;
import com.laimengchao.sso.settings.client.dto.NoticeBizHandledRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 每月 3 号 12:00 自动确认上月仍未确认的考勤，并把对应员工的确认待办置为已读。
 * <p>
 * 口径与 {@link AttendanceConfirmNoticeJob} 一致：遍历在职且有账号的员工，
 * 已确认的跳过（幂等），未确认的调用 attendanceService.confirm 落库后置读。
 * 单员工失败不影响其他人；置读失败不回滚已确认结果。
 * <p>
 * 触发由调度中心配置（cron 0 0 12 3 * ?）。支持 ctx.param("month") 手动指定。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AttendanceConfirmAutoJob implements JobHandler {

    private final EmployeeMapper employeeMapper;
    private final AttendanceMonthMapper monthMapper;
    private final AttendanceService attendanceService;
    private final NoticeApi noticeApi;

    @Override
    public String name() {
        return "attendanceConfirmAuto";
    }

    @Override
    public JobResult execute(JobContext ctx) {
        YearMonth target = resolveTargetMonth(ctx);
        String month = target.toString();

        List<Employee> employees = employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                .in(Employee::getStatus, EmployeeStatus.PROBATION.getCode(), EmployeeStatus.ACTIVE.getCode())
                .isNotNull(Employee::getAccountId));

        // 已确认的员工跳过，保证补跑幂等
        Set<Long> confirmed = new HashSet<>();
        for (AttendanceMonth row : monthMapper.selectList(new LambdaQueryWrapper<AttendanceMonth>()
                .eq(AttendanceMonth::getMonth, month)
                .eq(AttendanceMonth::getConfirmed, 1))) {
            confirmed.add(row.getEmployeeId());
        }

        int autoConfirmed = 0;
        int handled = 0;
        for (Employee emp : employees) {
            if (confirmed.contains(emp.getId())) {
                continue;
            }
            try {
                // 走系统级确认（调度无登录上下文，不能走带数据范围校验的 confirm）
                attendanceService.confirmSystem(month, emp.getId());
                autoConfirmed++;
                // 逐人精确置读该员工该月待办
                try {
                    NoticeBizHandledRequest req = new NoticeBizHandledRequest();
                    req.setBizType(AttendanceConfirmCodes.BIZ_TYPE);
                    req.setBizId(AttendanceConfirmCodes.bizId(emp.getId(), month));
                    var res = noticeApi.bizHandled(req);
                    if (res != null && res.ok()) {
                        handled++;
                    }
                } catch (Exception e) {
                    log.warn("自动确认后代办置读失败 employeeId={} month={}：{}", emp.getId(), month, e.getMessage());
                }
            } catch (Exception e) {
                log.error("自动确认员工考勤失败 employeeId={} month={}", emp.getId(), month, e);
            }
        }
        log.info("考勤自动确认完成 month={} 自动确认={} 人，置读={} 人", month, autoConfirmed, handled);
        return JobResult.ok("月份=" + month + " 自动确认 " + autoConfirmed + " 人，置读 " + handled + " 人");
    }

    private YearMonth resolveTargetMonth(JobContext ctx) {
        String param = ctx.param("month");
        if (param != null && !param.isBlank()) {
            return YearMonth.parse(param.trim());
        }
        return YearMonth.now().minusMonths(1);
    }
}
