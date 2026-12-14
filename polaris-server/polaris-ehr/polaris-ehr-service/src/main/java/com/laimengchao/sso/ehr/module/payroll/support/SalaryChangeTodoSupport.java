package com.laimengchao.sso.ehr.module.payroll.support;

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

import java.util.Map;

/**
 * 薪资异动单据业务待办接入：单据保存后发给制单人，审批终审（通过/驳回/撤回）后置读，删除随单移除。
 * 与资产 AssetTodoSupport / 薪资核算 PayrollNoticeSupport 同款：规则码先在
 * settings.cfg_notice_rule 登记（本批 SQL），待办 bizType 用独立命名空间 ehr.todo.*，
 * 避免与审批模板 bizType（ehr.salary.change.approve）混淆。通知失败只记日志，不回滚主流程。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SalaryChangeTodoSupport {

    /** 业务待办 bizType（独立命名空间） */
    public static final String BIZ_TODO = "ehr.todo.salary.change";
    /** 待办规则码 */
    public static final String RULE_TODO = "ehr.salary.change.todo";

    private final NoticeApi noticeApi;

    @Value("${ehr.web-base-url:http://localhost:5195}")
    private String webBaseUrl;

    /** 单据保存：发给制单人；调用方在事务内传实体落库后的 id/no */
    public void created(Long id, String no, String title) {
        Long accountId = AccountContext.getAccountId();
        if (accountId == null || id == null) {
            log.warn("薪资异动待办跳过（无制单人或单据 ID）：bizId={} accountId={}", id, accountId);
            return;
        }
        String applicant = AccountContext.getUsername();
        String link = link("/payroll?tab=change&changeId=" + id);
        afterCommit(() -> send(accountId, applicant, id, no, title, link));
    }

    /** 审批终审：通过/驳回/撤回都算办理完成，待办统一置读 */
    public void handled(Long id) {
        if (id == null) return;
        afterCommit(() -> {
            try {
                NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
                dto.setBizType(BIZ_TODO);
                dto.setBizId(String.valueOf(id));
                noticeApi.bizHandled(dto);
            } catch (Exception e) {
                log.warn("关闭薪资异动待办失败 bizId={}：{}", id, e.getMessage());
            }
        });
    }

    /** 单据删除：随单移除待办 */
    public void deleted(Long id) {
        if (id == null) return;
        afterCommit(() -> {
            try {
                NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
                dto.setBizType(BIZ_TODO);
                dto.setBizId(String.valueOf(id));
                noticeApi.bizDelete(dto);
            } catch (Exception e) {
                log.warn("删除薪资异动待办失败 bizId={}：{}", id, e.getMessage());
            }
        });
    }

    private void send(Long accountId, String applicant, Long id, String no, String title, String link) {
        NoticeSendRequest dto = new NoticeSendRequest();
        dto.setRuleCode(RULE_TODO);
        dto.setAccountId(accountId);
        dto.setBizType(BIZ_TODO);
        dto.setBizId(String.valueOf(id));
        dto.setBizNo(no == null ? "" : no);
        dto.setApplicantName(applicant == null ? "" : applicant);
        dto.setTitle("待办：薪资异动 " + (no == null ? "" : no));
        dto.setContent("薪资异动单据「" + nvl(title) + "」（" + nvl(no) + "）已保存，请及时处理。详情：" + link);
        dto.setLink(link);
        dto.setModule("人事中心");
        dto.setVars(Map.of("title", nvl(title), "bizNo", nvl(no),
                "applicantName", nvl(applicant), "link", link));
        try {
            var res = noticeApi.send(dto);
            if (res == null || !res.ok()) {
                log.warn("薪资异动待办未成功：ruleCode={} bizId={} resp={}", RULE_TODO, id, res);
            }
        } catch (Exception e) {
            log.warn("薪资异动待办发送失败（不影响主流程）：ruleCode={} bizId={} {}", RULE_TODO, id, e.getMessage());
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
