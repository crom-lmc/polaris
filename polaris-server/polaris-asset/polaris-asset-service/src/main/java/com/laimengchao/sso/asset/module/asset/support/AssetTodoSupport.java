package com.laimengchao.sso.asset.module.asset.support;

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
import java.util.Map;

/**
 * 资产三类单据业务待办接入：盘点/折旧/报废单据保存后发给制单人，审批终审后置读，删除随单移除。
 * 与合同 ContractTodoSupport 同款：规则码先在 settings.cfg_notice_rule 登记（234 SQL），
 * 通知失败只记日志，不回滚主流程。待办 bizType 用独立命名空间，避免与审批模板 bizType 混淆。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssetTodoSupport {

    /** 业务待办 bizType（独立命名空间） */
    public static final String BIZ_CHECK = "asset.todo.check";
    public static final String BIZ_DEPRECIATION = "asset.todo.depreciation";
    public static final String BIZ_DISPOSE = "asset.todo.dispose";

    /** 待办规则码 */
    public static final String RULE_CHECK = "asset.check.todo";
    public static final String RULE_DEPRECIATION = "asset.depreciation.todo";
    public static final String RULE_DISPOSE = "asset.dispose.todo";

    private final NoticeApi noticeApi;

    @Value("${asset.web-base-url:http://localhost:5193}")
    private String webBaseUrl;

    /** 单据保存：发给制单人；调用方须在事务内传实体落库后的 id/no */
    public void created(String bizType, String ruleCode, Long id, String no, String title, String linkPath) {
        Long accountId = AccountContext.getAccountId();
        if (accountId == null || id == null) {
            log.warn("资产单据待办跳过（无制单人或单据 ID）：bizType={} bizId={} accountId={}", bizType, id, accountId);
            return;
        }
        String applicantName = AccountContext.getUsername();
        String link = link(linkPath, no);
        afterCommit(() -> send(accountId, applicantName, bizType, ruleCode, id, no, title, link));
    }

    /** 审批终审：通过/驳回/撤回都算办理完成，待办统一置读 */
    public void handled(String bizType, String bizId) {
        if (bizType == null || bizId == null) {
            return;
        }
        afterCommit(() -> {
            try {
                NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
                dto.setBizType(bizType);
                dto.setBizId(bizId);
                noticeApi.bizHandled(dto);
            } catch (Exception e) {
                log.warn("关闭资产单据待办失败 bizType={} bizId={}：{}", bizType, bizId, e.getMessage());
            }
        });
    }

    /** 单据删除：随单移除待办 */
    public void deleted(String bizType, Long id) {
        if (bizType == null || id == null) {
            return;
        }
        String bizId = String.valueOf(id);
        afterCommit(() -> {
            try {
                NoticeBizHandledRequest dto = new NoticeBizHandledRequest();
                dto.setBizType(bizType);
                dto.setBizId(bizId);
                noticeApi.bizDelete(dto);
            } catch (Exception e) {
                log.warn("删除资产单据待办失败 bizType={} bizId={}：{}", bizType, bizId, e.getMessage());
            }
        });
    }

    /** 审批模板 bizType → 业务待办 bizType；非三类返回 null */
    public static String todoBizTypeOfApproval(String approvalBizType) {
        if (approvalBizType == null) {
            return null;
        }
        return switch (approvalBizType) {
            case "asset.check.approve" -> BIZ_CHECK;
            case "asset.depreciation.approve" -> BIZ_DEPRECIATION;
            case "asset.dispose.approve" -> BIZ_DISPOSE;
            default -> null;
        };
    }

    private void send(Long accountId, String applicantName, String bizType, String ruleCode,
                      Long id, String no, String title, String link) {
        NoticeSendRequest dto = new NoticeSendRequest();
        dto.setRuleCode(ruleCode);
        dto.setAccountId(accountId);
        dto.setBizType(bizType);
        dto.setBizId(String.valueOf(id));
        dto.setBizNo(no == null ? "" : no);
        dto.setApplicantName(applicantName == null ? "" : applicantName);
        dto.setTitle("待办：" + (title == null ? "" : title));
        dto.setContent("单据「" + (title == null ? "" : title) + "」（" + (no == null ? "" : no) + "）已保存，请及时处理。详情：" + link);
        dto.setLink(link);
        dto.setModule("资产中心");
        dto.setVars(Map.of("title", title == null ? "" : title,
                "bizNo", no == null ? "" : no,
                "applicantName", applicantName == null ? "" : applicantName,
                "link", link));
        try {
            var res = noticeApi.send(dto);
            if (res == null || !res.ok()) {
                log.warn("资产单据待办未成功：ruleCode={} bizId={} resp={}", ruleCode, id, res);
            }
        } catch (Exception e) {
            log.warn("资产单据待办发送失败（不影响主流程）：ruleCode={} bizId={} {}", ruleCode, id, e.getMessage());
        }
    }

    private String link(String path, String no) {
        String base = webBaseUrl == null ? "" : webBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String encoded = URLEncoder.encode(no == null ? "" : no, StandardCharsets.UTF_8);
        return base + path + (encoded.isEmpty() ? "" : "?no=" + encoded);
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
