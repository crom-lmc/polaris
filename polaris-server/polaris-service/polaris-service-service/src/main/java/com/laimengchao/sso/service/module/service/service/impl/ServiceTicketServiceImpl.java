package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.common.EmbedPointService;
import com.laimengchao.sso.service.common.ServiceErrorCode;
import com.laimengchao.sso.service.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
import com.laimengchao.sso.service.module.service.entity.ServiceTicket;
import com.laimengchao.sso.service.module.service.entity.ServiceTicketLog;
import com.laimengchao.sso.service.module.service.mapper.ServiceTicketLogMapper;
import com.laimengchao.sso.service.module.service.mapper.ServiceTicketMapper;
import com.laimengchao.sso.service.module.service.service.ServiceAssignmentRuleService;
import com.laimengchao.sso.service.module.service.support.ServiceApprovalSupport;
import com.laimengchao.sso.service.module.service.support.ServiceNoticeSupport;
import com.laimengchao.sso.service.module.service.service.ServiceTicketService;
import com.laimengchao.sso.service.security.DataScopeService;
import com.laimengchao.sso.settings.client.api.DictApi;
import com.laimengchao.sso.settings.client.dto.DictItemResponse;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 服务台一期实现：数据范围统一 org_code 前缀，服务事项只取 settings 字典。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ServiceTicketServiceImpl implements ServiceTicketService {

    private static final String DICT_CATEGORY = "service.category";
    private static final String DICT_ITEM = "service.item";
    private static final Set<String> EDITABLE = Set.of("DRAFT", "WAITING", "PROCESSING");
    private static final Set<String> TERMINAL = Set.of("RESOLVED", "CLOSED", "REJECTED", "CANCELLED");

    private final ServiceTicketMapper ticketMapper;
    private final ServiceTicketLogMapper logMapper;
    private final DataScopeService dataScopeService;
    private final DictApi dictApi;
    private final com.laimengchao.sso.service.common.BizNoService bizNoService;
    private final ServiceAssignmentRuleService assignmentRuleService;
    private final EmbedPointService embedPointService;
    private final ServiceApprovalSupport approvalSupport;
    private final ServiceNoticeSupport noticeSupport;

    @Value("${service.web-base-url:http://localhost:5192}")
    private String webBaseUrl;

    @Override
    public ServiceResponses.CatalogResponse catalog(String category) {
        List<ServiceResponses.CatalogItemResponse> categories = new ArrayList<>();
        for (DictItemResponse item : safeDict(DICT_CATEGORY)) {
            categories.add(catalogItem(item.getValue(), item.getLabel(), "", item.getRemark()));
        }
        List<ServiceResponses.CatalogItemResponse> items = new ArrayList<>();
        for (DictItemResponse item : safeDict(DICT_ITEM)) {
            String code = item.getValue() == null ? "" : item.getValue().trim();
            if (category != null && !category.isBlank() && !code.startsWith(prefixOf(category) + "-")) {
                continue;
            }
            items.add(catalogItem(code, item.getLabel(),
                    code.contains("-") ? code.substring(0, code.indexOf('-')) : "", item.getRemark()));
        }
        ServiceResponses.CatalogResponse out = new ServiceResponses.CatalogResponse();
        out.setCategories(categories);
        out.setItems(items);
        return out;
    }

    private ServiceResponses.CatalogItemResponse catalogItem(String value, String label,
                                                              String category, String remark) {
        ServiceResponses.CatalogItemResponse row = new ServiceResponses.CatalogItemResponse();
        row.setValue(value);
        row.setLabel(label);
        row.setCategory(category);
        row.setRemark(remark);
        return row;
    }

    @Override
    public PageResult<ServiceTicket> list(String view, String keyword, String status, String category,
                                          long current, long size) {
        LambdaQueryWrapper<ServiceTicket> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, ServiceTicket::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(ServiceTicket::getNo, kw)
                    .or().like(ServiceTicket::getTitle, kw)
                    .or().like(ServiceTicket::getApplicantName, kw)
                    .or().like(ServiceTicket::getItemName, kw));
        }
        if (status != null && !status.isBlank()) q.eq(ServiceTicket::getStatus, status.trim());
        if (category != null && !category.isBlank()) q.eq(ServiceTicket::getCategory, category.trim());
        if ("mine".equalsIgnoreCase(view)) {
            q.eq(ServiceTicket::getApplicantId, currentAccountId());
        } else if ("pool".equalsIgnoreCase(view)) {
            q.in(ServiceTicket::getStatus, List.of("WAITING", "PROCESSING"));
        } else if ("handle".equalsIgnoreCase(view)) {
            q.eq(ServiceTicket::getHandlerName, AccountContext.getUsername() == null ? "" : AccountContext.getUsername());
        }
        q.orderByDesc(ServiceTicket::getCreatedAt);
        Page<ServiceTicket> page = ticketMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public ServiceTicket detail(String id) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceTicket create(ServiceRequests.TicketSaveRequest req) {
        validate(req);
        ServiceTicket row = new ServiceTicket();
        row.setNo(bizNoService.next(BizNoServiceImpl.TABLE_ARTICLE));
        apply(row, req);
        row.setApplicantId(currentAccountId());
        row.setApplicantName(AccountContext.getUsername() == null ? "" : AccountContext.getUsername());
        if (row.getOrgCode() == null || row.getOrgCode().isBlank()) {
            row.setOrgCode(scopeRoot());
        }
        if (row.getOrgCode() == null || row.getOrgCode().isBlank()) {
            throw new BizException(ServiceErrorCode.ORG_REQUIRED);
        }
        row.setStatus("DRAFT");
        ticketMapper.insert(row);
        log(row.getId(), "CREATE", "创建工单");
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.send("service.ticket.created", AccountContext.getAccountId(), "SERVICE_TICKET",
                String.valueOf(row.getId()), row.getNo(), row.getApplicantName(), row.getTitle(),
                detailLink(row.getId()), vars);
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceTicket update(String id, ServiceRequests.TicketSaveRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!EDITABLE.contains(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        validate(req);
        apply(row, req);
        ticketMapper.updateById(row);
        log(row.getId(), "UPDATE", "编辑工单");
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submit(String id) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"DRAFT".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        row.setStatus(approvalSupport.enabled() ? "PENDING" : "WAITING");
        ticketMapper.updateById(row);
        log(row.getId(), "SUBMIT", "提交工单");
        if (approvalSupport.enabled()) {
            String bizType = ServiceApprovalSupport.BIZ_TICKET;
            ApprovalStartRequest dto = approvalSupport.baseDTO(bizType, String.valueOf(row.getId()), row.getNo(),
                    "工单审批 · " + row.getTitle(), row.getDeptName());
            dto.getFormData().put("title", row.getTitle());
            dto.getFormData().put("itemCode", row.getItemCode());
            dto.getFormData().put("kind", row.getKind());
            dto.getFormData().put("urgency", row.getUrgency());
            try {
                approvalSupport.launch(() -> dto);
            } catch (RuntimeException e) {
                row.setStatus("DRAFT");
                ticketMapper.updateById(row);
                throw e;
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claim(String id, ServiceRequests.TicketActionRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"WAITING".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        row.setStatus("PROCESSING");
        String handler = actionHandler(req);
        if (handler.isBlank()) handler = assignmentRuleService.resolveHandler(row.getItemCode(), row.getCategory(), row.getDeptName());
        row.setHandlerName(handler);
        ticketMapper.updateById(row);
        log(row.getId(), "CLAIM", req == null || req.getNote() == null ? "认领工单" : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatch("service.ticket.assigned", noticeSupport.receivers("service.ticket.assigned"),
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                "待处理工单 · " + row.getTitle(), detailLink(row.getId()), vars);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resolve(String id, ServiceRequests.TicketActionRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"PROCESSING".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        row.setStatus("RESOLVED");
        ticketMapper.updateById(row);
        log(row.getId(), "RESOLVE", req == null || req.getNote() == null ? "处理完成" : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.send("service.ticket.resolved", Long.valueOf(row.getApplicantId() == null || row.getApplicantId().isBlank() ? "0" : row.getApplicantId()),
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getHandlerName(),
                "工单已处理 · " + row.getTitle(), detailLink(row.getId()), vars);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void close(String id, ServiceRequests.TicketActionRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"RESOLVED".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        row.setStatus("CLOSED");
        ticketMapper.updateById(row);
        log(row.getId(), "CLOSE", req == null || req.getNote() == null ? "关闭工单" : req.getNote());
        noticeSupport.handled("SERVICE_TICKET", String.valueOf(row.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchAssign(ServiceRequests.BatchAssignRequest req) {
        if (req == null || req.getTicketIds() == null || req.getTicketIds().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请先选择需要派单的工单");
        }
        String handler = req.getHandlerName() == null ? "" : req.getHandlerName().trim();
        if (handler.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择处理人");
        }
        for (String id : req.getTicketIds()) {
            ServiceTicket row = require(id);
            dataScopeService.assertCanAccessOrg(row.getOrgCode());
            if (!"WAITING".equals(row.getStatus()) && !"PROCESSING".equals(row.getStatus())) {
                throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
            }
            row.setStatus("PROCESSING");
            row.setHandlerName(handler);
            ticketMapper.updateById(row);
            log(row.getId(), "ASSIGN", req.getNote() == null || req.getNote().isBlank()
                    ? "批量派单至 " + handler : req.getNote());
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("title", row.getTitle());
            vars.put("no", row.getNo());
            vars.put("link", detailLink(row.getId()));
            noticeSupport.sendBatch("service.ticket.assigned", noticeSupport.receivers("service.ticket.assigned"),
                    "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                    "待处理工单 · " + row.getTitle(), detailLink(row.getId()), vars);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reassign(String id, ServiceRequests.TicketActionRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"WAITING".equals(row.getStatus()) && !"PROCESSING".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        String handler = actionHandler(req);
        if (handler.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择新的处理人");
        }
        row.setHandlerName(handler);
        ticketMapper.updateById(row);
        log(row.getId(), "REASSIGN", req == null || req.getNote() == null || req.getNote().isBlank()
                ? "转派至 " + handler : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatch("service.ticket.assigned", noticeSupport.receivers("service.ticket.assigned"),
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                "工单已转派 · " + row.getTitle(), detailLink(row.getId()), vars);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void note(String id, ServiceRequests.TicketNoteRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        log(row.getId(), "NOTE", req == null || req.getNote() == null || req.getNote().isBlank()
                ? "追加处理记录" : req.getNote());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void urge(String id, ServiceRequests.TicketNoteRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        log(row.getId(), "URGE", req == null || req.getNote() == null || req.getNote().isBlank()
                ? "催办处理进度" : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatch("service.ticket.urged", noticeSupport.receivers("service.ticket.urged"),
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                "催办工单 · " + row.getTitle(), detailLink(row.getId()), vars);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"DRAFT".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        ticketMapper.deleteById(row.getId());
        log(row.getId(), "DELETE", "删除工单");
    }

    @Override
    public ServiceResponses.DashboardResponse dashboard() {
        LambdaQueryWrapper<ServiceTicket> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, ServiceTicket::getOrgCode);
        List<ServiceTicket> all = ticketMapper.selectList(q);
        ServiceResponses.DashboardResponse out = new ServiceResponses.DashboardResponse();
        out.setTotal(all.size());
        out.setWaiting(all.stream().filter(r -> "WAITING".equals(r.getStatus())).count());
        out.setProcessing(all.stream().filter(r -> "PROCESSING".equals(r.getStatus())).count());
        out.setResolved(all.stream().filter(r -> TERMINAL.contains(r.getStatus())).count());
        out.setMine(all.stream().filter(r -> currentAccountId().equals(r.getApplicantId())).count());
        return out;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleApprovalResult(String bizId, boolean pass, Integer result) {
        Long id;
        try { id = Long.valueOf(bizId); } catch (Exception e) { log.warn("工单审批回调 bizId 非数字：{}", bizId); return; }
        ServiceTicket row = ticketMapper.selectById(id);
        if (row == null || !"PENDING".equals(row.getStatus())) {
            log.info("工单审批回调忽略：id={} status={}", id, row == null ? "deleted" : row.getStatus());
            return;
        }
        row.setStatus(pass ? "WAITING" : "DRAFT");
        ticketMapper.updateById(row);
        log(row.getId(), pass ? "APPROVED" : "REJECTED", result == null ? "" : "result=" + result);
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.send(pass ? "service.ticket.approved" : "service.ticket.rejected",
                Long.valueOf(row.getApplicantId() == null || row.getApplicantId().isBlank() ? "0" : row.getApplicantId()),
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                (pass ? "工单审批通过 · " : "工单审批未通过 · ") + row.getTitle(), detailLink(row.getId()), vars);
    }

    @Override
    public ServiceResponses.ApprovalInfoResponse approvalInfo(String id) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        return approvalSupport.toVO(approvalSupport.latest(String.valueOf(row.getId()),
                ServiceApprovalSupport.BIZ_TICKET, ServiceApprovalSupport.BIZ_TICKET_SENIOR));
    }

    private String detailLink(Long id) {
        return webBaseUrl + "/detail?id=" + id;
    }

    private void validate(ServiceRequests.TicketSaveRequest req) {
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "工单标题不能为空");
        }
        if (req.getItemCode() == null || req.getItemCode().isBlank()) {
            throw new BizException(ServiceErrorCode.TICKET_ITEM_REQUIRED);
        }
        if (req.getDescription() == null || req.getDescription().isBlank()) {
            throw new BizException(ServiceErrorCode.TICKET_DESC_REQUIRED);
        }
    }

    private void apply(ServiceTicket row, ServiceRequests.TicketSaveRequest req) {
        row.setTitle(req.getTitle().trim());
        row.setCategory(req.getCategory());
        row.setItemCode(req.getItemCode());
        row.setItemName(req.getItemName());
        row.setKind(req.getKind());
        row.setUrgency(req.getUrgency() == null || req.getUrgency().isBlank() ? "NORMAL" : req.getUrgency());
        row.setDescription(req.getDescription());
        row.setDeptName(req.getDeptName());
        row.setHandlerName(req.getHandlerName());
        row.setExpectDate(req.getExpectDate() == null ? LocalDate.now().plusDays(2) : req.getExpectDate());
        row.setSourceNo(req.getSourceNo());
        if (req.getOrgCode() != null && !req.getOrgCode().isBlank()) row.setOrgCode(req.getOrgCode());
    }

    private ServiceTicket require(String id) {
        ServiceTicket row = null;
        try {
            row = id == null || id.isBlank() ? null : ticketMapper.selectById(Long.valueOf(id));
        } catch (NumberFormatException ignored) {
            row = null;
        }
        if (row == null) throw new BizException(ServiceErrorCode.TICKET_NOT_FOUND);
        return row;
    }

    private void log(Long ticketId, String action, String note) {
        ServiceTicketLog row = new ServiceTicketLog();
        row.setTicketId(ticketId);
        row.setAction(action);
        row.setOperatorName(AccountContext.getUsername() == null ? "" : AccountContext.getUsername());
        row.setNote(note);
        row.setOrgCode(scopeRoot());
        logMapper.insert(row);
    }

    private String actionHandler(ServiceRequests.TicketActionRequest req) {
        if (req != null && req.getHandlerName() != null && !req.getHandlerName().isBlank()) return req.getHandlerName().trim();
        return "";
    }

    private String currentAccountId() {
        Long id = AccountContext.getAccountId();
        return id == null ? "" : String.valueOf(id);
    }

    private String scopeRoot() {
        String scope = dataScopeService.currentScopeCode();
        return scope == null || scope.isBlank() ? "" : scope.split(",")[0].trim();
    }

    private String prefixOf(String category) {
        return switch (category) {
            case "IT 服务", "IT" -> "IT";
            case "行政服务", "AD" -> "AD";
            case "HR 服务", "HR" -> "HR";
            default -> category;
        };
    }

    private List<DictItemResponse> safeDict(String typeCode) {
        var resp = dictApi.dictItems(typeCode);
        return resp == null || resp.getData() == null ? List.of() : resp.getData();
    }

}
