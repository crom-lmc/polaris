package com.laimengchao.sso.service.module.service.support;

import com.laimengchao.sso.settings.client.api.NoticeApi;
import com.laimengchao.sso.settings.client.dto.NoticeBizHandledRequest;
import com.laimengchao.sso.settings.client.dto.NoticeSendRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;

/** 服务台消息接入：所有消息必须先在 settings.cfg_notice_rule 注册 ruleCode；失败不回滚主流程。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ServiceNoticeSupport {

    private final NoticeApi noticeApi;

    /**
     * 通知只在本地事务提交后发送：避免「通知已发出但主流程回滚」的幽灵提醒，
     * 也避免 Feign 超时把业务事务拖住。当前无事务（如审批回调之外的只读场景）时立即发送。
     */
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

    /** 按规则码查接收人再群发；接收人查询同样放在事务提交后，失败不影响主流程。 */
    public void sendBatchByRule(String ruleCode, String bizType, String bizId, String bizNo,
                                String applicantName, String title, String link, Map<String, String> vars) {
        afterCommit(() -> {
            List<Long> ids = receivers(ruleCode);
            if (!ids.isEmpty()) doSendBatch(ruleCode, ids, bizType, bizId, bizNo, applicantName, title, link, vars);
        });
    }

    public void send(String ruleCode, Long accountId, String bizType, String bizId, String bizNo,
                     String applicantName, String title, String link, Map<String, String> vars) {
        if (accountId == null) return;
        afterCommit(() -> doSend(ruleCode, accountId, bizType, bizId, bizNo, applicantName, title, link, vars));
    }

    private void doSend(String ruleCode, Long accountId, String bizType, String bizId, String bizNo,
                        String applicantName, String title, String link, Map<String, String> vars) {
        NoticeSendRequest dto = new NoticeSendRequest();
        dto.setRuleCode(ruleCode);
        dto.setAccountId(accountId);
        dto.setBizType(bizType);
        dto.setBizId(bizId);
        dto.setBizNo(bizNo);
        dto.setApplicantName(applicantName);
        dto.setTitle(title);
        dto.setLink(link);
        dto.setModule("服务台");
        if (vars != null) dto.setVars(vars);
        try {
            var res = noticeApi.send(dto);
            if (res == null || !res.ok()) log.warn("服务台消息未成功：ruleCode={} bizId={} resp={}", ruleCode, bizId, res);
        } catch (Exception e) {
            log.warn("服务台消息发送失败（不影响主流程）：ruleCode={} bizId={} {}", ruleCode, bizId, e.getMessage());
        }
    }

    public void sendBatch(String ruleCode, List<Long> accountIds, String bizType, String bizId, String bizNo,
                          String applicantName, String title, String link, Map<String, String> vars) {
        if (accountIds == null || accountIds.isEmpty()) return;
        afterCommit(() -> doSendBatch(ruleCode, accountIds, bizType, bizId, bizNo, applicantName, title, link, vars));
    }

    private void doSendBatch(String ruleCode, List<Long> accountIds, String bizType, String bizId, String bizNo,
                             String applicantName, String title, String link, Map<String, String> vars) {
        NoticeSendRequest dto = new NoticeSendRequest();
        dto.setRuleCode(ruleCode);
        dto.setAccountIds(accountIds);
        dto.setBizType(bizType);
        dto.setBizId(bizId);
        dto.setBizNo(bizNo);
        dto.setApplicantName(applicantName);
        dto.setTitle(title);
        dto.setLink(link);
        dto.setModule("服务台");
        if (vars != null) dto.setVars(vars);
        try {
            var res = noticeApi.sendBatch(dto);
            if (res == null || !res.ok()) log.warn("服务台批量消息未成功：ruleCode={} bizId={} resp={}", ruleCode, bizId, res);
        } catch (Exception e) {
            log.warn("服务台批量消息发送失败（不影响主流程）：ruleCode={} bizId={} {}", ruleCode, bizId, e.getMessage());
        }
    }

    public List<Long> receivers(String ruleCode) {
        try {
            var res = noticeApi.ruleReceivers(ruleCode);
            if (res == null || !res.ok() || res.getData() == null) return List.of();
            return res.getData().get("accountIds") == null ? List.of() : res.getData().get("accountIds");
        } catch (Exception e) {
            log.warn("读取服务台消息规则接收人失败 ruleCode={}：{}", ruleCode, e.getMessage());
            return List.of();
        }
    }

    public void handled(String bizType, String bizId) {
        afterCommit(() -> doHandled(bizType, bizId));
    }

    private void doHandled(String bizType, String bizId) {
        try {
            NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
            dto.setBizType(bizType);
            dto.setBizId(bizId);
            noticeApi.bizHandled(dto);
        } catch (Exception e) {
            log.warn("关闭服务台待办失败 bizType={} bizId={}：{}", bizType, bizId, e.getMessage());
        }
    }
}
