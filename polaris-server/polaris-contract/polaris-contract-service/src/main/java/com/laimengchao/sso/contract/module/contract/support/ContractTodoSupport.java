package com.laimengchao.sso.contract.module.contract.support;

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
 * 合同平台单据待办接入：保存后发给制单人，审批终审后置读，单据删除随单移除。
 * 规则码必须先在 settings.cfg_notice_rule 登记；通知失败只记日志，不回滚主流程。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContractTodoSupport {

    /** 待办 bizType 用独立的 todo 命名空间，避免与审批模板 bizType 混淆 */
    public static final String BIZ_PLAN = "contract.todo.plan";
    public static final String BIZ_CONTRACT = "contract.todo.contract";
    public static final String BIZ_PAYMENT_PLAN = "contract.todo.payment-plan";

    public static final String RULE_PLAN = "contract.plan.todo";
    public static final String RULE_CONTRACT = "contract.contract.todo";
    public static final String RULE_PAYMENT_PLAN = "contract.payment-plan.todo";

    private final NoticeApi noticeApi;

    @Value("${contract.detail-base-url:http://localhost:5189}")
    private String webBaseUrl;

    /** 单据保存：发给制单人；调用方须在事务内传实体落库后的 id/no */
    public void created(String bizType, String ruleCode, Long id, String no, String title, String linkPath) {
        Long accountId = AccountContext.getAccountId();
        if (accountId == null || id == null) {
            log.warn("合同待办跳过（无制单人或单据 ID）：bizType={} bizId={} accountId={}", bizType, id, accountId);
            return;
        }
        // 事务提交后账号上下文已被清理，必须在注册回调前取好展示字段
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
                log.warn("关闭合同单据待办失败 bizType={} bizId={}：{}", bizType, bizId, e.getMessage());
            }
        });
    }

    /** 单据删除：随单移除待办（settings 侧逻辑删除，消息中心不再展示） */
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
                log.warn("删除合同单据待办失败 bizType={} bizId={}：{}", bizType, bizId, e.getMessage());
            }
        });
    }

    /** 审批中心 bizType → 待办 bizType；项目、黑名单等非三类单据返回 null */
    public static String todoBizTypeOfApproval(String approvalBizType) {
        if (approvalBizType == null) {
            return null;
        }
        return switch (approvalBizType) {
            case "contract.plan" -> BIZ_PLAN;
            case "contract.purchase", "contract.purchase.senior", "contract.sales" -> BIZ_CONTRACT;
            case "contract.payment", "contract.payment.senior",
                 "contract.receipt", "contract.receipt.senior" -> BIZ_PAYMENT_PLAN;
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
        dto.setModule("合同平台");
        dto.setVars(Map.of("title", title == null ? "" : title,
                "bizNo", no == null ? "" : no,
                "applicantName", applicantName == null ? "" : applicantName));
        try {
            var res = noticeApi.send(dto);
            if (res == null || !res.ok()) {
                log.warn("合同待办未成功：ruleCode={} bizId={} resp={}", ruleCode, id, res);
            }
        } catch (Exception e) {
            log.warn("合同待办发送失败（不影响主流程）：ruleCode={} bizId={} {}", ruleCode, id, e.getMessage());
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
