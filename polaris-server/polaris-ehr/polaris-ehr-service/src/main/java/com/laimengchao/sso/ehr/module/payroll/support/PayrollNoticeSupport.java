package com.laimengchao.sso.ehr.module.payroll.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.settings.client.api.NoticeApi;
import com.laimengchao.sso.settings.client.dto.NoticeBizHandledRequest;
import com.laimengchao.sso.settings.client.dto.NoticeSendRequest;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 发薪业务待办与消息：单据保存后发制单人待办，审批终审置读，删除随单移除；
 * 财务发放成功/失败发结果消息。规则码先在 settings.cfg_notice_rule 登记（242 SQL）。
 * 通知失败只记日志，不回滚主流程。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayrollNoticeSupport {

    public static final String BIZ_TODO = "ehr.todo.payroll";
    public static final String RULE_TODO = "ehr.payroll.todo";
    public static final String RULE_PAID = "ehr.payroll.paid";
    public static final String RULE_FAILED = "ehr.payroll.failed";
    /** 员工薪资确认待办：bizId = employeeId|period，逐人精确置读 */
    public static final String BIZ_CONFIRM = "ehr.payroll.confirm";
    public static final String RULE_CONFIRM = "ehr.payroll.confirm";
    /** 全员薪资发放提醒：channel=2 站内消息，bizType 与结果消息区分，不参与置读 */
    public static final String RULE_PAID_ALL = "ehr.payroll.paid.all";
    public static final String BIZ_PAID_ALL = "ehr.payroll.paid.all";

    private final NoticeApi noticeApi;
    private final EmployeeMapper employeeMapper;

    @Value("${ehr.web-base-url:http://localhost:5195}")
    private String webBaseUrl;

    /** 单据保存：发给制单人。 */
    public void created(Long id, String no, String title) {
        Long accountId = AccountContext.getAccountId();
        if (accountId == null || id == null) return;
        String applicant = AccountContext.getUsername();
        String link = link("/payroll?no=" + no);
        afterCommit(() -> send(RULE_TODO, accountId, BIZ_TODO, String.valueOf(id), no, title, applicant,
                "待办：薪资核算单 " + no,
                "薪资核算单「" + nvl(title) + "」（" + nvl(no) + "）已保存，请及时处理。详情：" + link, link));
    }

    /** 审批终审：置读业务待办。 */
    public void handled(String bizId) {
        if (bizId == null) return;
        afterCommit(() -> {
            try {
                NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
                dto.setBizType(BIZ_TODO);
                dto.setBizId(bizId);
                noticeApi.bizHandled(dto);
            } catch (Exception e) {
                log.warn("关闭发薪待办失败 bizId={}：{}", bizId, e.getMessage());
            }
        });
    }

    /** 删除单据：移除待办。 */
    public void deleted(Long id) {
        if (id == null) return;
        afterCommit(() -> {
            try {
                NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
                dto.setBizType(BIZ_TODO);
                dto.setBizId(String.valueOf(id));
                noticeApi.bizDelete(dto);
            } catch (Exception e) {
                log.warn("删除发薪待办失败 bizId={}：{}", id, e.getMessage());
            }
        });
    }

    /**
     * 发薪日给员工发「确认薪资」待办。由调度中心任务触发，非事务上下文直接发送。
     * bizId 固定为 employeeId|period，员工确认/自动确认后据此精确置读。
     */
    public void confirmTodo(Long accountId, String bizId, String period, String no, String link) {
        if (accountId == null || bizId == null) return;
        Map<String, String> vars = Map.of("period", nvl(period), "bizNo", nvl(no), "link", nvl(link));
        send(RULE_CONFIRM, accountId, BIZ_CONFIRM, bizId, period, period, "薪资中心",
                "待办：确认 " + nvl(period) + " 薪资",
                "请确认 " + nvl(period) + " 薪资明细。每月 13 号 18:00 前未确认的，系统将自动确认。点击本待办可查看并确认本人薪资。",
                link, vars);
    }

    /** 员工确认或自动确认后，置读对应薪资确认待办。 */
    public void confirmHandled(String bizId) {
        if (bizId == null) return;
        try {
            NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
            dto.setBizType(BIZ_CONFIRM);
            dto.setBizId(bizId);
            noticeApi.bizHandled(dto);
        } catch (Exception e) {
            log.warn("关闭薪资确认待办失败 bizId={}：{}", bizId, e.getMessage());
        }
    }

    /** 发放成功/失败结果消息。bizType 与待办区分，避免误置读。 */
    public void result(String ruleCode, String bizType, Long accountId, Long id, String no, String title,
                       String content, String error) {
        if (accountId == null || id == null) return;
        String link = link("/payroll?no=" + no);
        Map<String, String> vars = Map.of(
                "title", nvl(title), "bizNo", nvl(no), "error", nvl(error), "link", link);
        String prefix = RULE_PAID.equals(ruleCode) ? "发薪完成：" : "发薪失败：";
        afterCommit(() -> send(ruleCode, accountId, bizType, String.valueOf(id), no, title, "",
                prefix + nvl(no), content, link, vars));
    }

    /**
     * 发薪成功后给全员发「XX月薪资已发放，请查收」站内消息。
     * 接收人：在职(30 试用期/40 在职) 且已开户(account_id 非空) 的员工，去重。
     * 群发失败只记日志，不影响发薪主流程。
     */
    public void paidAll(String period, String no) {
        try {
            List<Long> accountIds = new ArrayList<>();
            for (Employee e : employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                    .in(Employee::getStatus, 30, 40)
                    .isNotNull(Employee::getAccountId))) {
                accountIds.add(e.getAccountId());
            }
            accountIds.removeIf(Objects::isNull);
            accountIds = accountIds.stream().distinct().toList();
            if (accountIds.isEmpty()) {
                log.warn("全员薪资发放提醒接收人为空 period={} no={}", period, no);
                return;
            }
            String safePeriod = nvl(period);
            String link = link("/payroll-self");
            Map<String, String> vars = Map.of("period", safePeriod, "bizNo", nvl(no), "link", link);
            NoticeSendRequest dto = new NoticeSendRequest();
            dto.setRuleCode(RULE_PAID_ALL);
            dto.setAccountIds(accountIds);
            dto.setChannel(2); // 站内消息，绝不生成待办
            dto.setBizType(BIZ_PAID_ALL);
            dto.setBizId(nvl(no));
            dto.setBizNo(nvl(no));
            dto.setModule("薪资中心");
            dto.setApplicantName("");
            dto.setTitle(safePeriod + " 薪资已发放");
            dto.setContent(safePeriod + " 薪资已发放，请查收！详情：" + link);
            dto.setLink(link);
            dto.setVars(vars);
            var res = noticeApi.sendBatch(dto);
            log.info("全员薪资发放提醒已提交 period={} no={} receivers={} resp={}",
                    period, no, accountIds.size(), res == null ? null : res.getData());
        } catch (Exception e) {
            log.warn("全员薪资发放提醒失败（不影响主流程）period={} no={}：{}", period, no, e.getMessage());
        }
    }

    private void send(String ruleCode, Long accountId, String bizType, String bizId, String no,
                      String title, String applicant, String sendTitle, String content, String link) {
        send(ruleCode, accountId, bizType, bizId, no, title, applicant, sendTitle, content, link, Map.of());
    }

    private void send(String ruleCode, Long accountId, String bizType, String bizId, String no,
                      String title, String applicant, String sendTitle, String content, String link,
                      Map<String, String> extraVars) {
        NoticeSendRequest dto = new NoticeSendRequest();
        dto.setRuleCode(ruleCode);
        dto.setAccountId(accountId);
        dto.setBizType(bizType);
        dto.setBizId(bizId);
        dto.setBizNo(nvl(no));
        dto.setApplicantName(nvl(applicant));
        dto.setTitle(sendTitle);
        dto.setContent(content);
        dto.setLink(link);
        dto.setModule("人事中心");
        java.util.Map<String, String> vars = new java.util.HashMap<>(extraVars);
        vars.put("title", nvl(title));
        vars.put("bizNo", nvl(no));
        vars.put("applicantName", nvl(applicant));
        vars.put("link", link);
        dto.setVars(vars);
        try {
            var res = noticeApi.send(dto);
            if (res == null || !res.ok()) {
                log.warn("发薪通知未成功：ruleCode={} bizId={} resp={}", ruleCode, bizId, res);
            }
        } catch (Exception e) {
            log.warn("发薪通知发送失败（不影响主流程）：ruleCode={} bizId={} {}", ruleCode, bizId, e.getMessage());
        }
    }

    private String link(String path) {
        String base = webBaseUrl == null ? "" : webBaseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + path;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
