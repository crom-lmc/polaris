package com.laimengchao.sso.wiki.module.wiki.controller;

import com.laimengchao.sso.audit.client.api.AuditApi;
import com.laimengchao.sso.audit.client.dto.AuditQuery;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.wiki.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 审计日志代理：固定 app=wiki，用户只能看本域审计事件。 */
@RestController
@RequestMapping("/api/wiki/audits")
@RequiredArgsConstructor
public class WikiAuditController {

    private final AuditApi auditApi;

    @GetMapping
    @Permit(PermissionCodes.WIKI_STATS_LIST)
    public R<?> list(@RequestParam(value = "page", defaultValue = "1") int page,
                     @RequestParam(value = "size", defaultValue = "10") int size,
                     @RequestParam(value = "action", required = false) String action,
                     @RequestParam(value = "operator", required = false) String operator,
                     @RequestParam(value = "result", required = false) String result,
                     @RequestParam(value = "startDate", required = false) String startDate,
                     @RequestParam(value = "endDate", required = false) String endDate) {
        AuditQuery.Request req = new AuditQuery.Request();
        req.setPage(page);
        req.setSize(size);
        req.setApp("wiki");
        req.setAction(action);
        req.setOperator(operator);
        req.setResult(result);
        req.setStartDate(startDate);
        req.setEndDate(endDate);
        AuditQuery.ResultResponse data = auditApi.queryEvents(req).getData();
        return R.ok(data == null ? new AuditQuery.ResultResponse() : data);
    }
}
