package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
import com.laimengchao.sso.service.module.service.service.ServiceTicketService;
import com.laimengchao.sso.service.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 工单主接口：我的工单、工单池、接单处理共用一套状态机，前端按钮只作可见入口。 */
@RestController
@RequestMapping("/api/service/tickets")
@RequiredArgsConstructor
public class ServiceTicketController {

    private final ServiceTicketService ticketService;

    @GetMapping
    @Permit(value = {PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_POOL_LIST,
            PermissionCodes.SERVICE_HANDLE_LIST, PermissionCodes.SERVICE_DETAIL_LIST})
    public R<PageResult<ServiceResponses.TicketResponse>> list(
            @RequestParam(value = "view", required = false, defaultValue = "mine") String view,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "statuses", required = false) String statuses,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "urgency", required = false) String urgency,
            @RequestParam(value = "current", required = false, defaultValue = "1") long current,
            @RequestParam(value = "size", required = false, defaultValue = "20") long size) {
        return R.ok(ServiceResponses.page(ticketService.list(view, keyword, status, statuses, category, urgency, current, size),
                ServiceResponses.TicketResponse::from));
    }

    @GetMapping("/{id}")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_POOL_LIST,
            PermissionCodes.SERVICE_HANDLE_LIST, PermissionCodes.SERVICE_DETAIL_LIST})
    public R<ServiceResponses.TicketResponse> detail(@PathVariable("id") String id) {
        return R.ok(ServiceResponses.TicketResponse.from(ticketService.detail(id)));
    }

    @PostMapping
    @Permit(PermissionCodes.SERVICE_TICKET_CREATE)
    public R<ServiceResponses.TicketResponse> create(@RequestBody ServiceRequests.TicketSaveRequest req) {
        return R.ok(ServiceResponses.TicketResponse.from(ticketService.create(req)));
    }

    @PutMapping("/{id}")
    @Permit(PermissionCodes.SERVICE_TICKET_EDIT)
    public R<ServiceResponses.TicketResponse> update(@PathVariable("id") String id, @RequestBody ServiceRequests.TicketSaveRequest req) {
        return R.ok(ServiceResponses.TicketResponse.from(ticketService.update(id, req)));
    }

    @PostMapping("/{id}/submit")
    @Permit(PermissionCodes.SERVICE_TICKET_SUBMIT)
    public R<Void> submit(@PathVariable("id") String id) {
        ticketService.submit(id);
        return R.ok();
    }

    @PostMapping("/{id}/claim")
    @Permit(PermissionCodes.SERVICE_TICKET_CLAIM)
    public R<Void> claim(@PathVariable("id") String id, @RequestBody(required = false) ServiceRequests.TicketActionRequest req) {
        ticketService.claim(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/resolve")
    @Permit(PermissionCodes.SERVICE_TICKET_RESOLVE)
    public R<Void> resolve(@PathVariable("id") String id, @RequestBody(required = false) ServiceRequests.TicketActionRequest req) {
        ticketService.resolve(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/close")
    @Permit(PermissionCodes.SERVICE_TICKET_CLOSE)
    public R<Void> close(@PathVariable("id") String id, @RequestBody(required = false) ServiceRequests.TicketActionRequest req) {
        ticketService.close(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/reopen")
    @Permit(PermissionCodes.SERVICE_TICKET_CLOSE)
    public R<Void> reopen(@PathVariable("id") String id, @RequestBody(required = false) ServiceRequests.TicketActionRequest req) {
        ticketService.reopen(id, req);
        return R.ok();
    }

    @PostMapping("/batch-assign")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_CLAIM, PermissionCodes.SERVICE_TICKET_RESOLVE})
    public R<Void> batchAssign(@RequestBody ServiceRequests.BatchAssignRequest req) {
        ticketService.batchAssign(req);
        return R.ok();
    }

    @PostMapping("/{id}/reassign")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_CLAIM, PermissionCodes.SERVICE_TICKET_RESOLVE})
    public R<Void> reassign(@PathVariable("id") String id, @RequestBody ServiceRequests.TicketActionRequest req) {
        ticketService.reassign(id, req);
        return R.ok();
    }

    @PostMapping("/{id}/notes")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_TICKET_CLAIM,
            PermissionCodes.SERVICE_TICKET_RESOLVE})
    public R<Void> note(@PathVariable("id") String id, @RequestBody ServiceRequests.TicketNoteRequest req) {
        ticketService.note(id, req);
        return R.ok();
    }

    @GetMapping("/{id}/logs")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_POOL_LIST,
            PermissionCodes.SERVICE_HANDLE_LIST, PermissionCodes.SERVICE_DETAIL_LIST})
    public R<List<ServiceResponses.TicketLogResponse>> logs(@PathVariable("id") String id) {
        return R.ok(ticketService.logs(id));
    }

    @PostMapping("/{id}/urge")
    @Permit(PermissionCodes.SERVICE_TICKET_URGE)
    public R<Void> urge(@PathVariable("id") String id, @RequestBody(required = false) ServiceRequests.TicketNoteRequest req) {
        ticketService.urge(id, req);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @Permit(PermissionCodes.SERVICE_TICKET_DELETE)
    public R<Void> delete(@PathVariable("id") String id) {
        ticketService.delete(id);
        return R.ok();
    }

    @GetMapping("/{id}/approval")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_POOL_LIST,
            PermissionCodes.SERVICE_HANDLE_LIST, PermissionCodes.SERVICE_DETAIL_LIST})
    public R<ServiceResponses.ApprovalInfoResponse> approval(@PathVariable("id") String id) {
        return R.ok(ticketService.approvalInfo(id));
    }

    @GetMapping("/dashboard")
    @Permit(PermissionCodes.SERVICE_DASHBOARD_VIEW)
    public R<ServiceResponses.DashboardResponse> dashboard() {
        return R.ok(ticketService.dashboard());
    }

    @GetMapping("/overview")
    @Permit(PermissionCodes.SERVICE_DASHBOARD_VIEW)
    public R<ServiceResponses.OverviewResponse> overview() {
        return R.ok(ticketService.overview());
    }
}
