package com.laimengchao.sso.asset.module.asset.support;

import com.laimengchao.sso.settings.client.api.NoticeApi;
import com.laimengchao.sso.settings.client.dto.NoticeBizHandledRequest;
import com.laimengchao.sso.settings.client.dto.NoticeSendRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/** 资产中心消息接入：所有消息必须先在 settings.cfg_notice_rule 注册 ruleCode；失败不回滚主流程。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssetNoticeSupport {

    private final NoticeApi noticeApi;

    public void send(String ruleCode, Long accountId, String bizType, String bizId, String bizNo,
                     String applicantName, String title, String link, Map<String, String> vars) {
        if (accountId == null) return;
        NoticeSendRequest dto = new NoticeSendRequest();
        dto.setRuleCode(ruleCode);
        dto.setAccountId(accountId);
        dto.setBizType(bizType);
        dto.setBizId(bizId);
        dto.setBizNo(bizNo);
        dto.setApplicantName(applicantName);
        dto.setTitle(title);
        dto.setLink(link);
        dto.setModule("资产中心");
        if (vars != null) dto.setVars(vars);
        try {
            var res = noticeApi.send(dto);
            if (res == null || !res.ok()) log.warn("资产中心消息未成功：ruleCode={} bizId={} resp={}", ruleCode, bizId, res);
        } catch (Exception e) {
            log.warn("资产中心消息发送失败（不影响主流程）：ruleCode={} bizId={} {}", ruleCode, bizId, e.getMessage());
        }
    }

    public void sendBatch(String ruleCode, List<Long> accountIds, String bizType, String bizId, String bizNo,
                          String applicantName, String title, String link, Map<String, String> vars) {
        if (accountIds == null || accountIds.isEmpty()) return;
        NoticeSendRequest dto = new NoticeSendRequest();
        dto.setRuleCode(ruleCode);
        dto.setAccountIds(accountIds);
        dto.setBizType(bizType);
        dto.setBizId(bizId);
        dto.setBizNo(bizNo);
        dto.setApplicantName(applicantName);
        dto.setTitle(title);
        dto.setLink(link);
        dto.setModule("资产中心");
        if (vars != null) dto.setVars(vars);
        try {
            var res = noticeApi.sendBatch(dto);
            if (res == null || !res.ok()) log.warn("资产中心批量消息未成功：ruleCode={} bizId={} resp={}", ruleCode, bizId, res);
        } catch (Exception e) {
            log.warn("资产中心批量消息发送失败（不影响主流程）：ruleCode={} bizId={} {}", ruleCode, bizId, e.getMessage());
        }
    }

    public List<Long> receivers(String ruleCode) {
        try {
            var res = noticeApi.ruleReceivers(ruleCode);
            if (res == null || !res.ok() || res.getData() == null) return List.of();
            return res.getData().get("accountIds") == null ? List.of() : res.getData().get("accountIds");
        } catch (Exception e) {
            log.warn("读取资产中心消息规则接收人失败 ruleCode={}：{}", ruleCode, e.getMessage());
            return List.of();
        }
    }

    public void handled(String bizType, String bizId) {
        try {
            NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
            dto.setBizType(bizType);
            dto.setBizId(bizId);
            noticeApi.bizHandled(dto);
        } catch (Exception e) {
            log.warn("关闭资产中心待办失败 bizType={} bizId={}：{}", bizType, bizId, e.getMessage());
        }
    }
}
