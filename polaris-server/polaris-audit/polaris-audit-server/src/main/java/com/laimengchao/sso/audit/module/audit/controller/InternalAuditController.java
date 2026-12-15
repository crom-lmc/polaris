package com.laimengchao.sso.audit.module.audit.controller;

import com.laimengchao.sso.audit.module.audit.dto.AuditEventBatchRequest;

import com.laimengchao.sso.audit.client.dto.AuditEventRequest;
import com.laimengchao.sso.audit.client.dto.AuditQuery;
import com.laimengchao.sso.audit.client.dto.LoginStatsQueryRequest;
import com.laimengchao.sso.audit.client.dto.LoginStatsResult;
import com.laimengchao.sso.audit.module.audit.entity.AuditEvent;
import com.laimengchao.sso.audit.module.audit.service.AuditEventService;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 服务间审计接口（/internal/audit/**，不经网关，X-Internal-Token 准入）。
 * <p>
 * 两个来源：业务服务经 audit-client 的 AuditApi 补语义；网关 WebClient 异步兜底全量访问。
 * 上报是「尽力而为」——接收端自身任何异常都不应回传给调用方造成业务失败。
 */
@RestController
@RequestMapping("/internal/audit")
@RequiredArgsConstructor
public class InternalAuditController {

    private final AuditEventService auditEventService;

    @PostMapping("/event")
    public R<Void> report(@RequestBody AuditEventRequest request) {
        auditEventService.record(request);
        return R.ok();
    }

    @PostMapping("/events")
    public R<Void> reportBatch(@RequestBody AuditEventBatchRequest requests) {
        auditEventService.recordBatch(requests);
        return R.ok();
    }

    /** 账号中心概览：登录统计走审计库，原 sso_login_log 已下线。 */
    @PostMapping("/login-stats")
    public R<LoginStatsResult> loginStats(@RequestBody LoginStatsQueryRequest query) {
        return R.ok(auditEventService.loginStats(query));
    }

    /**
     * 服务间审计查询：由业务服务（如 wiki）代理本域审计日志。
     * 强制按 app 过滤，调用方只能看自己 app 的事件。
     */
    @PostMapping("/events/query")
    public R<AuditQuery.ResultResponse> queryEvents(@RequestBody AuditQuery.Request query) {
        AuditQuery.Request q = query == null ? new AuditQuery.Request() : query;
        int page = q.getPage() == null || q.getPage() < 1 ? 1 : q.getPage();
        int size = q.getSize() == null || q.getSize() < 1 ? 10 : Math.min(q.getSize(), 200);
        LocalDate start = parseDate(q.getStartDate());
        LocalDate end = parseDate(q.getEndDate());
        PageResult<AuditEvent> p = auditEventService.page(page, size, q.getApp(), q.getEventCategory(),
                q.getAction(), q.getOperator(), null, q.getResult(), null, start, end);
        AuditQuery.ResultResponse out = new AuditQuery.ResultResponse();
        out.setPage(p.getPage());
        out.setSize(p.getSize());
        out.setTotal(p.getTotal());
        out.setRecords(p.getRecords() == null ? List.of() : p.getRecords().stream()
                .map(this::toEvent).collect(Collectors.toList()));
        return R.ok(out);
    }

    private static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private AuditQuery.Event toEvent(AuditEvent e) {
        AuditQuery.Event vo = new AuditQuery.Event();
        vo.setId(String.valueOf(e.getId()));
        vo.setApp(e.getApp());
        vo.setEventCategory(e.getEventCategory());
        vo.setAction(e.getAction());
        vo.setRequestPath(e.getRequestPath());
        vo.setOperatorName(e.getOperatorName());
        vo.setTargetType(e.getTargetType());
        vo.setTargetId(e.getTargetId());
        vo.setDetail(e.getDetail());
        vo.setResult(e.getResult());
        vo.setCreatedAt(e.getCreatedAt() == null ? null : e.getCreatedAt().toString());
        return vo;
    }
}
