package com.laimengchao.sso.ehr.schedule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceDaily;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceExceptionNotice;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceDailyMapper;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceExceptionNoticeMapper;
import com.laimengchao.sso.ehr.module.attendance.service.AttendanceCalendarService;
import com.laimengchao.sso.ehr.module.attendance.support.AttendanceExceptionNoticeSupport;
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

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 每个工作日 09:00 扫描「前一个工作日」的考勤日结果，给迟到/早退/缺卡/旷工的员工
 * 各发一条站内消息。消息是 kind=2，消息中心点击即置读；不改变待办只能在业务办结后置读的规则。
 * <p>
 * 触发由调度中心配置（cron 0 0 9 * * ?）。支持 ctx.param("date") 手动指定要扫描的日期，
 * 便于补跑。同一员工同一工作日只发一条，重复执行由 ehr_attendance_exception_notice 幂等拦截。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AttendanceExceptionNoticeJob implements JobHandler {

    private final AttendanceDailyMapper dailyMapper;
    private final EmployeeMapper employeeMapper;
    private final AttendanceExceptionNoticeMapper noticeLogMapper;
    private final AttendanceCalendarService calendarService;
    private final NoticeApi noticeApi;

    @Value("${ehr.web-base-url:http://127.0.0.1:5179}")
    private String webBaseUrl;

    @Override
    public String name() {
        return "attendanceExceptionNotice";
    }

    @Override
    public JobResult execute(JobContext ctx) {
        LocalDate target = resolveTarget(ctx);
        List<AttendanceDaily> rows = dailyMapper.selectList(new LambdaQueryWrapper<AttendanceDaily>()
                .eq(AttendanceDaily::getWorkDate, target)
                .in(AttendanceDaily::getStatus, AttendanceExceptionNoticeSupport.EXCEPTION_STATUSES));
        if (rows == null || rows.isEmpty()) {
            return JobResult.ok("日期=" + target + " 无迟到/早退/缺卡等异常，跳过");
        }

        Set<Long> employeeIds = rows.stream().map(AttendanceDaily::getEmployeeId).filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        Map<Long, Employee> employeeMap = new HashMap<>();
        if (!employeeIds.isEmpty()) {
            for (Employee emp : employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                    .in(Employee::getId, employeeIds))) {
                employeeMap.put(emp.getId(), emp);
            }
        }

        String link = AttendanceExceptionNoticeSupport.link(webBaseUrl, target);
        int sent = 0;
        int skipped = 0;
        int failed = 0;
        for (AttendanceDaily row : rows) {
            Employee emp = employeeMap.get(row.getEmployeeId());
            if (emp == null || emp.getAccountId() == null) {
                skipped++;
                continue;
            }
            String bizId = AttendanceExceptionNoticeSupport.bizId(emp.getId(), target);
            AttendanceExceptionNotice logRow = new AttendanceExceptionNotice();
            logRow.setId(IdWorker.getId());
            logRow.setEmployeeId(emp.getId());
            logRow.setReceiverId(emp.getAccountId());
            logRow.setWorkDate(target);
            logRow.setBizType(AttendanceExceptionNoticeSupport.BIZ_TYPE);
            logRow.setBizId(bizId);
            // 先登记再发：登记成功才发，重复执行直接跳过；发送失败删除登记，下次可重试
            int registered = noticeLogMapper.insertIgnore(logRow.getId(), logRow.getEmployeeId(),
                    logRow.getReceiverId(), logRow.getWorkDate(), logRow.getBizType(), logRow.getBizId());
            if (registered == 0) {
                skipped++;
                continue;
            }
            try {
                String detail = AttendanceExceptionNoticeSupport.detail(row);
                String name = emp.getName() == null || emp.getName().isBlank() ? "员工" : emp.getName();
                NoticeSendRequest dto = new NoticeSendRequest();
                dto.setRuleCode(AttendanceExceptionNoticeSupport.RULE_CODE);
                dto.setChannel(2); // 强制站内「消息」，点击查看即已读；待办仍需业务办结才置读
                dto.setAccountId(emp.getAccountId());
                dto.setBizType(AttendanceExceptionNoticeSupport.BIZ_TYPE);
                dto.setBizId(bizId);
                dto.setBizNo(target.toString());
                dto.setApplicantName(AttendanceExceptionNoticeSupport.MODULE);
                dto.setModule(AttendanceExceptionNoticeSupport.MODULE);
                dto.setTitle("考勤异常提醒 · " + target);
                dto.setContent(name + " " + target + " " + detail + "，点击查看本人打卡记录并补卡或核对。");
                dto.setLink(link);
                dto.setVars(Map.of("date", target.toString(), "detail", detail, "name", name));
                var res = noticeApi.send(dto);
                if (res != null && res.ok() && Boolean.TRUE.equals(res.getData())) {
                    sent++;
                } else {
                    failed++;
                    log.warn("考勤异常消息未落库 employeeId={} date={} resp={}", emp.getId(), target, res);
                    noticeLogMapper.deleteById(logRow.getId());
                }
            } catch (Exception e) {
                failed++;
                log.warn("考勤异常消息发送失败 employeeId={} date={} err={}",
                        emp.getId(), target, e.getMessage());
                noticeLogMapper.deleteById(logRow.getId());
            }
        }
        return JobResult.ok("日期=" + target + " 异常 " + rows.size() + " 人，发送 " + sent
                + " 条，跳过 " + skipped + " 条，失败 " + failed + " 条");
    }

    private LocalDate resolveTarget(JobContext ctx) {
        String param = ctx.param("date");
        if (param != null && !param.isBlank()) {
            return LocalDate.parse(param.trim());
        }
        return calendarService.previousWorkday(LocalDate.now());
    }
}
