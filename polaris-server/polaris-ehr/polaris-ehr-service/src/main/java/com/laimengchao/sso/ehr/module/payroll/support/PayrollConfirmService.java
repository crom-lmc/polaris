package com.laimengchao.sso.ehr.module.payroll.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.ehr.module.payroll.entity.Payroll;
import com.laimengchao.sso.ehr.module.payroll.entity.PayrollItem;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollItemMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 员工薪资确认的调度支撑：每月 11 号（核算单 10 号起可生成）发确认待办，13 号未确认自动确认。
 * <p>
 * 幂等：待办发送后回写 confirm_notice_at，重复跑不会重复发；自动确认只处理 PENDING。
 * bizId 采用 employeeId|period，员工自助确认与自动确认共用同一置读口径。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayrollConfirmService {

    /** 已进入财务/发放环节（即审批通过）的单据才需要员工确认 */
    private static final Set<String> CONFIRMABLE_STATUS = Set.of(
            "FINANCE_PROCESSING", "FINANCE_FAILED", "PAID");
    private static final String PENDING = "PENDING";

    private final PayrollMapper payrollMapper;
    private final PayrollItemMapper itemMapper;
    private final EmployeeMapper employeeMapper;
    private final PayrollNoticeSupport noticeSupport;

    @Value("${ehr.web-base-url:http://127.0.0.1:5179}")
    private String webBaseUrl;

    /** 11 号：给该期薪资单中的员工发确认待办，返回发送人数。 */
    public int sendNotices(String period) {
        List<Payroll> payrolls = payrollsOf(period);
        if (payrolls.isEmpty()) return 0;
        List<Long> payrollIds = payrolls.stream().map(Payroll::getId).collect(Collectors.toList());
        Map<Long, Payroll> payrollById = payrolls.stream()
                .collect(Collectors.toMap(Payroll::getId, Function.identity(), (a, b) -> a));
        Map<Long, Employee> empById = employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                        .isNotNull(Employee::getAccountId))
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity(), (a, b) -> a));

        int sent = 0;
        for (PayrollItem item : itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                .in(PayrollItem::getPayrollId, payrollIds))) {
            String status = item.getConfirmStatus() == null || item.getConfirmStatus().isBlank()
                    ? PENDING : item.getConfirmStatus();
            if (!PENDING.equals(status)) continue;
            if (item.getConfirmNoticeAt() != null) continue;
            Employee emp = empById.get(item.getEmployeeId());
            if (emp == null || emp.getAccountId() == null) continue;
            Payroll p = payrollById.get(item.getPayrollId());
            if (p == null) continue;
            try {
                String bizId = item.getEmployeeId() + "|" + period;
                noticeSupport.confirmTodo(emp.getAccountId(), bizId, period, p.getNo(), link(period, p.getNo()));
                itemMapper.update(null, new LambdaUpdateWrapper<PayrollItem>()
                        .eq(PayrollItem::getId, item.getId())
                        .set(PayrollItem::getConfirmNoticeAt, LocalDateTime.now()));
                sent++;
            } catch (Exception e) {
                log.error("薪资确认待办发送失败 itemId={} employeeId={} period={}",
                        item.getId(), item.getEmployeeId(), period, e);
            }
        }
        return sent;
    }

    /** 13 号：把仍未确认的明细自动确认并置读待办，返回自动确认人数。 */
    public int autoConfirm(String period) {
        List<Payroll> payrolls = payrollsOf(period);
        if (payrolls.isEmpty()) return 0;
        List<Long> payrollIds = payrolls.stream().map(Payroll::getId).collect(Collectors.toList());

        int auto = 0;
        for (PayrollItem item : itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                .in(PayrollItem::getPayrollId, payrollIds)
                .eq(PayrollItem::getConfirmStatus, PENDING))) {
            try {
                itemMapper.update(null, new LambdaUpdateWrapper<PayrollItem>()
                        .eq(PayrollItem::getId, item.getId())
                        .eq(PayrollItem::getConfirmStatus, PENDING)
                        .set(PayrollItem::getConfirmStatus, "AUTO_CONFIRMED")
                        .set(PayrollItem::getConfirmedAt, LocalDateTime.now())
                        .set(PayrollItem::getConfirmRemark, "到期未确认，系统自动确认"));
                // 只有更新成功（未并发手工确认）才置读待办
                // 只有发过待办的明细才需要置读，避免误清其他消息
                if (item.getConfirmNoticeAt() != null) {
                    noticeSupport.confirmHandled(item.getEmployeeId() + "|" + period);
                }
                auto++;
            } catch (Exception e) {
                log.error("薪资自动确认失败 itemId={} employeeId={} period={}",
                        item.getId(), item.getEmployeeId(), period, e);
            }
        }
        return auto;
    }

    private List<Payroll> payrollsOf(String period) {
        if (period == null || period.isBlank()) return List.of();
        return payrollMapper.selectList(new LambdaQueryWrapper<Payroll>()
                .eq(Payroll::getPeriod, period.trim())
                .in(Payroll::getStatus, CONFIRMABLE_STATUS));
    }

    private String link(String period, String no) {
        String base = webBaseUrl == null ? "" : webBaseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + "/payroll-self?period=" + period + "&no=" + url(no);
    }

    private static String url(String s) {
        try {
            return java.net.URLEncoder.encode(nvl(s), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return nvl(s);
        }
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
