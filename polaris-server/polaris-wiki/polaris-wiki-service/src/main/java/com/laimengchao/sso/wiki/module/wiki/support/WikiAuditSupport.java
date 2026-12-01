package com.laimengchao.sso.wiki.module.wiki.support;

import com.laimengchao.sso.audit.client.api.AuditApi;
import com.laimengchao.sso.audit.client.dto.AuditEventRequest;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 审计上报：失败只 warn，不回滚业务。Support 不拆接口。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WikiAuditSupport {

    private final AuditApi auditApi;

    public void report(String action, String targetType, String targetId, String detail) {
        try {
            AuditEventRequest req = new AuditEventRequest();
            req.setApp("wiki");
            req.setEventCategory("BUSINESS");
            req.setAction(action);
            req.setRequestPath("/api/wiki/**");
            req.setOperatorType("USER");
            Long accountId = AccountContext.getAccountId();
            req.setOperatorId(accountId == null ? null : String.valueOf(accountId));
            req.setOperatorName(AccountContext.getUsername());
            req.setTargetType(targetType);
            req.setTargetId(targetId);
            req.setDetail(detail);
            req.setResult("success");
            auditApi.report(req);
        } catch (Exception e) {
            log.warn("wiki 审计上报失败 action={} target={}：{}", action, targetId, e.getMessage());
        }
    }
}
