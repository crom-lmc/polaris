package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.client.api.AccountApi;
import com.laimengchao.sso.client.dto.AccountUser;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.common.EmbedPointService;
import com.laimengchao.sso.service.common.ServiceErrorCode;
import com.laimengchao.sso.service.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
import com.laimengchao.sso.service.module.service.entity.ServiceSatisfaction;
import com.laimengchao.sso.service.module.service.entity.ServiceTicket;
import com.laimengchao.sso.service.module.service.entity.ServiceTicketLog;
import com.laimengchao.sso.service.module.service.mapper.ServiceSatisfactionMapper;
import com.laimengchao.sso.service.module.service.mapper.ServiceTicketLogMapper;
import com.laimengchao.sso.service.module.service.mapper.ServiceTicketMapper;
import com.laimengchao.sso.service.module.service.service.ServiceAssignmentRuleService;
import com.laimengchao.sso.service.module.service.support.ServiceApprovalSupport;
import com.laimengchao.sso.service.module.service.support.ServiceAttachments;
import com.laimengchao.sso.service.module.service.support.ServiceHtmlSanitizer;
import com.laimengchao.sso.service.module.service.support.ServiceNoticeSupport;
import com.laimengchao.sso.service.module.service.service.ServiceTicketService;
import com.laimengchao.sso.service.security.DataScopeService;
import com.laimengchao.sso.settings.client.api.DictApi;
import com.laimengchao.sso.settings.client.api.SlaThresholdApi;
import com.laimengchao.sso.settings.client.dto.DictItemResponse;
import com.laimengchao.sso.settings.client.dto.SlaThresholdResponse;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    /** 完成态工单禁止再追加处理记录；RESOLVED（待确认）允许申请人继续沟通/打回，故不含。 */
    private static final Set<String> FINISHED_FOR_NOTE = Set.of("CLOSED", "REJECTED", "CANCELLED");
    /** 首次受理响应：派单/认领/公开沟通，自动派单也算受理起点，但不把系统建单/提交算作响应。 */
    private static final Set<String> RESPONSE_ACTIONS = Set.of("ASSIGN", "AUTO_ASSIGN", "CLAIM", "NOTE");
    /** 解决后再次出现这些动作，说明不是一次性解决。 */
    private static final Set<String> REOPEN_ACTIONS = Set.of("NOTE", "URGE", "REOPEN", "TRANSFER", "REASSIGN");
    /** 催办只允许未终态工单，避免对已完成/驳回工单继续骚扰。 */
    private static final Set<String> URGE_ALLOWED = Set.of("WAITING", "PROCESSING", "RESOLVED");

    private final AccountApi accountApi;
    private final ServiceTicketMapper ticketMapper;
    private final ServiceTicketLogMapper logMapper;
    private final ServiceSatisfactionMapper satisfactionMapper;
    private final DataScopeService dataScopeService;
    private final DictApi dictApi;
    private final SlaThresholdApi slaThresholdApi;
    private final com.laimengchao.sso.service.common.BizNoService bizNoService;
    private final ServiceAssignmentRuleService assignmentRuleService;
    private final EmbedPointService embedPointService;
    private final ServiceApprovalSupport approvalSupport;
    private final ServiceNoticeSupport noticeSupport;
    private final ServiceAttachments attachments;

    @Value("${service.web-base-url:http://localhost:5192}")
    private String webBaseUrl;

    /** dashboard 指标缓存：聚合 SQL 扫全量日志约 1~2s，页面高频读取，按数据范围+账号短 TTL 缓存。 */
    private final java.util.concurrent.ConcurrentHashMap<String, DashboardCacheEntry> dashboardCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final long DASHBOARD_CACHE_TTL_MS = 30_000L;

    private static final class DashboardCacheEntry {
        private final long at;
        private final Object value;
        private DashboardCacheEntry(long at, Object value) {
            this.at = at;
            this.value = value;
        }
    }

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
    public PageResult<ServiceTicket> list(String view, String keyword, String status, String statuses,
                                          String category, String urgency, long current, long size) {
        LambdaQueryWrapper<ServiceTicket> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, ServiceTicket::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(ServiceTicket::getNo, kw)
                    .or().like(ServiceTicket::getTitle, kw)
                    .or().like(ServiceTicket::getApplicantName, kw)
                    .or().like(ServiceTicket::getItemName, kw)
                    .or().like(ServiceTicket::getDeptName, kw)
                    .or().like(ServiceTicket::getHandlerName, kw));
        }
        if (status != null && !status.isBlank()) q.eq(ServiceTicket::getStatus, status.trim());
        // 「已完成」是多个终态的并集，前端 tab 传 statuses=RESOLVED,CLOSED,REJECTED,CANCELLED。
        if (statuses != null && !statuses.isBlank()) {
            List<String> values = java.util.Arrays.stream(statuses.split(","))
                    .map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
            if (!values.isEmpty()) q.in(ServiceTicket::getStatus, values);
        }
        if (category != null && !category.isBlank()) q.eq(ServiceTicket::getCategory, category.trim());
        if (urgency != null && !urgency.isBlank()) q.eq(ServiceTicket::getUrgency, urgency.trim());
        // view 白名单：mine/pool/handle/all 之外的取值一律退化为 mine，不能借未知 view 绕过口径。
        String safeView = view == null ? "mine" : view.trim().toLowerCase();
        if (!List.of("mine", "pool", "handle", "all").contains(safeView)) safeView = "mine";
        // 只有坐席/管理员能看组织内他人工单；普通申请人的 all/pool/handle 一律收窄到本人申请。
        boolean agentView = isServiceAgent() || AccountContext.isSuperAdmin();
        if ("mine".equals(safeView) || !agentView) {
            q.eq(ServiceTicket::getApplicantId, currentAccountId());
        }
        if ("pool".equals(safeView)) {
            q.in(ServiceTicket::getStatus, List.of("WAITING", "PROCESSING"));
        } else if ("handle".equals(safeView)) {
            // handlerName 存 EHR 中文姓名，拼音登录名永远匹配不到，需用账号中文名查询。
            q.eq(ServiceTicket::getHandlerName, currentDisplayName());
        }
        q.orderByDesc(ServiceTicket::getCreatedAt);
        Page<ServiceTicket> page = ticketMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        fillSlaText(page.getRecords());
        fillRating(page.getRecords());
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public ServiceTicket detail(String id) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        fillSlaText(List.of(row));
        fillRating(List.of(row));
        return row;
    }

    /**
     * 按工单 ID 批量回填本工单的评价摘要。坐席角色没有 satisfaction:list 权限，
     * 满意度列表接口对其不可用；评价摘要必须随工单详情/列表一起下发，坐席处理页才能在
     * 对话末尾展示发起人评价。只按 ticket_id 精确匹配，不套 dataScope（工单本身已鉴权）。
     */
    private void fillRating(List<ServiceTicket> rows) {
        if (rows == null || rows.isEmpty()) return;
        List<Long> ids = rows.stream().map(ServiceTicket::getId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return;
        Map<Long, ServiceSatisfaction> byTicket = new HashMap<>();
        satisfactionMapper.selectList(new LambdaQueryWrapper<ServiceSatisfaction>()
                        .in(ServiceSatisfaction::getTicketId, ids))
                .forEach(rating -> byTicket.putIfAbsent(rating.getTicketId(), rating));
        rows.forEach(row -> row.setRating(byTicket.get(row.getId())));
    }

    @Override
    public String attachmentFileIds(String id) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        return row.getFileIds() == null ? "" : row.getFileIds();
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
        String nextStatus = approvalSupport.enabled() ? "PENDING" : "WAITING";
        changeStatus(row.getId(), "DRAFT", nextStatus, null);
        row.setStatus(nextStatus);
        log(row.getId(), "SUBMIT", "提交工单");
        if (!approvalSupport.enabled()) {
            // 无审批：工单进入待受理后立即按分派规则自动派单；未命中规则则保持 WAITING 留在工单池。
            autoAssign(row);
        } else {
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
                changeStatus(row.getId(), "PENDING", "DRAFT", null);
                row.setStatus("DRAFT");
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
        String handler = actionHandler(req);
        if (handler.isBlank()) handler = currentDisplayName();
        if (handler.isBlank()) handler = assignmentRuleService.resolveHandler(row.getItemCode(), row.getCategory(), row.getDeptName());
        changeStatus(row.getId(), "WAITING", "PROCESSING", handler);
        row.setStatus("PROCESSING");
        row.setHandlerName(handler);
        log(row.getId(), "CLAIM", req == null || req.getNote() == null ? "认领工单" : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatchByRule("service.ticket.assigned",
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
        // 只能处理指派给自己的工单，避免坐席对组织内他人工单点「标记已解决」。
        if (!AccountContext.isSuperAdmin() && !isCurrentAgent(row)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能处理指派给自己的工单");
        }
        changeStatus(row.getId(), "PROCESSING", "RESOLVED", null);
        row.setStatus("RESOLVED");
        log(row.getId(), "RESOLVE", req == null || req.getNote() == null ? "处理完成" : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.send("service.ticket.resolved", Long.valueOf(row.getApplicantId() == null || row.getApplicantId().isBlank() ? "0" : row.getApplicantId()),
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getHandlerName(),
                "工单已处理 · " + row.getTitle(), detailLink(row.getId()), vars);
        // 单据处理完成即置读：配置中心「工单待处理提醒」生成的待办不再停留在统一待办里。
        // close() 也保留同一次幂等置读，覆盖「处理完成后申请人才确认」的两段式流程。
        noticeSupport.handled("SERVICE_TICKET", String.valueOf(row.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void close(String id, ServiceRequests.TicketActionRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"RESOLVED".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        if (!AccountContext.isSuperAdmin() && !isCurrentApplicant(row)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有申请人可以确认完成");
        }
        changeStatus(row.getId(), "RESOLVED", "CLOSED", null);
        row.setStatus("CLOSED");
        log(row.getId(), "CLOSE", req == null || req.getNote() == null ? "关闭工单" : req.getNote());
        noticeSupport.handled("SERVICE_TICKET", String.valueOf(row.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reopen(String id, ServiceRequests.TicketActionRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"RESOLVED".equals(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        if (!AccountContext.isSuperAdmin() && !isCurrentApplicant(row)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有申请人可以打回工单");
        }
        // 打回保留原处理人：退回给原坐席继续处理，状态回到 PROCESSING 重新进入处理中。
        changeStatus(row.getId(), "RESOLVED", "PROCESSING", null);
        row.setStatus("PROCESSING");
        log(row.getId(), "REOPEN", req == null || req.getNote() == null || req.getNote().isBlank()
                ? "申请人确认未解决，退回处理中" : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatchByRule("service.ticket.urged",
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                "工单被打回 · " + row.getTitle(), detailLink(row.getId()), vars);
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
            changeStatus(row.getId(), row.getStatus(), "PROCESSING", handler);
            row.setStatus("PROCESSING");
            row.setHandlerName(handler);
            log(row.getId(), "ASSIGN", req.getNote() == null || req.getNote().isBlank()
                    ? "批量派单至 " + handler : req.getNote());
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("title", row.getTitle());
            vars.put("no", row.getNo());
            vars.put("link", detailLink(row.getId()));
            noticeSupport.sendBatchByRule("service.ticket.assigned",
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
        // 转派只允许当前处理人（或超级管理员），避免任意坐席改派他人在手工单。
        if (!AccountContext.isSuperAdmin() && !isCurrentAgent(row)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能转派指派给自己的工单");
        }
        String handler = actionHandler(req);
        if (handler.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择新的处理人");
        }
        changeHandler(row.getId(), row.getStatus(), handler);
        row.setHandlerName(handler);
        log(row.getId(), "REASSIGN", req == null || req.getNote() == null || req.getNote().isBlank()
                ? "转派至 " + handler : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatchByRule("service.ticket.assigned",
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                "工单已转派 · " + row.getTitle(), detailLink(row.getId()), vars);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void note(String id, ServiceRequests.TicketNoteRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        // 已完成/已关闭/已驳回的工单不能再追加消息（RESOLVED 待确认阶段仍需沟通，故不在此列）。
        if (FINISHED_FOR_NOTE.contains(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        String content = req == null || req.getNote() == null ? "" : req.getNote().trim();
        if (content.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "请输入处理记录");
        // 申请人只能给自己的工单发言；坐席/管理员按组织数据范围可给范围内工单发言。
        if (!isCurrentApplicant(row) && !isServiceAgent()) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能给自己的工单追加处理记录");
        }
        // 后端统一白名单清洗，避免绕过前端直接写库造成存储型 XSS。
        content = ServiceHtmlSanitizer.clean(content);
        // 发言人不信客户端自报：一律由服务端按当前账号解析，防止消息被渲染到对方一侧。
        // 附件 file_id 随处理记录落库，读取时再签名，保证附件长期可见且不会随签名过期失效。
        log(row.getId(), "NOTE", content, currentDisplayName(), req == null ? "" : req.getFileIds());
    }

    @Override
    public List<ServiceResponses.TicketLogResponse> logs(String id) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        return logMapper.selectList(new LambdaQueryWrapper<ServiceTicketLog>()
                        .eq(ServiceTicketLog::getTicketId, row.getId())
                        .orderByAsc(ServiceTicketLog::getCreatedAt)
                        .orderByAsc(ServiceTicketLog::getId))
                .stream()
                .map(e -> ServiceResponses.TicketLogResponse.from(
                        e, logRole(row, e), attachments.sign(e.getFileIds())))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void urge(String id, ServiceRequests.TicketNoteRequest req) {
        ServiceTicket row = require(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!URGE_ALLOWED.contains(row.getStatus())) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
        if (!AccountContext.isSuperAdmin() && !isCurrentApplicant(row) && !isCurrentAgent(row)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能催办自己发起或自己处理的工单");
        }
        log(row.getId(), "URGE", req == null || req.getNote() == null || req.getNote().isBlank()
                ? "催办处理进度" : req.getNote());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatchByRule("service.ticket.urged",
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
        // 指标按数据范围+账号短 TTL 缓存：聚合 SQL 要扫全量日志，页面/统计高频读，避免每次都算。
        String scopeCode = dataScopeService.currentScopeCode();
        String accountId = currentAccountId();
        String cacheKey = (scopeCode == null ? "" : scopeCode) + "|" + (accountId == null ? "" : accountId);
        long now = System.currentTimeMillis();
        DashboardCacheEntry cached = dashboardCache.get(cacheKey);
        if (cached != null && now - cached.at < DASHBOARD_CACHE_TTL_MS) return (ServiceResponses.DashboardResponse) cached.value;
        synchronized (this) {
            cached = dashboardCache.get(cacheKey);
            if (cached != null && now - cached.at < DASHBOARD_CACHE_TTL_MS) return (ServiceResponses.DashboardResponse) cached.value;
            ServiceResponses.DashboardResponse out = computeDashboard(scopeCode, accountId);
            dashboardCache.put(cacheKey, new DashboardCacheEntry(System.currentTimeMillis(), out));
            // 只保留当前在用的一批 key，避免长期运行缓存无界增长。
            if (dashboardCache.size() > 64) dashboardCache.keySet().removeIf(k -> !k.equals(cacheKey));
            return out;
        }
    }

    /** 用两条聚合 SQL 一次算出全部指标，替代批量游标；口径与原 Java 累加完全一致。 */
    private ServiceResponses.DashboardResponse computeDashboard(String scopeCode, String accountId) {
        String scopeSql = scopeSqlOf(scopeCode);
        SlaThresholds thresholds = loadSlaThresholds();
        String slaCase = slaCaseSql(thresholds);
        YearMonth month = YearMonth.now();
        String monthStart = month.atDay(1).atStartOfDay().toString();
        String monthEnd = month.plusMonths(1).atDay(1).atStartOfDay().toString();

        Map<String, Object> base = ticketMapper.dashboardBase(accountId == null ? "" : accountId, scopeSql);
        // dashboardQuality 是 svc_ticket LEFT JOIN svc_ticket_log，两表都有 org_code，scopeSql 带 t. 前缀消歧。
        String joinedScope = scopeSql.replace("org_code", "t.org_code");
        Map<String, Object> quality = ticketMapper.dashboardQuality(joinedScope, slaCase, monthStart, monthEnd);

        ServiceResponses.DashboardResponse out = new ServiceResponses.DashboardResponse();
        out.setTotal(num(base.get("total")));
        out.setWaiting(num(base.get("waiting")));
        out.setProcessing(num(base.get("processing")));
        out.setResolved(num(base.get("resolved")));
        out.setMine(num(base.get("mine")));

        long responseSample = num(quality.get("response_sample"));
        long resolveSample = num(quality.get("resolve_sample"));
        long firstSolve = num(quality.get("first_solve"));
        long slaSample = num(quality.get("sla_sample"));
        long slaMet = num(quality.get("sla_met"));
        long slaMonthSample = num(quality.get("sla_month_sample"));
        long slaMonthMet = num(quality.get("sla_month_met"));
        out.setResponseSample(responseSample);
        out.setResolveSample(resolveSample);
        out.setFirstSolveSample(firstSolve);
        if (responseSample > 0) out.setAvgResponseMinutes(round1(dbl(quality.get("avg_response_minutes"))));
        if (resolveSample > 0) {
            out.setAvgResolveHours(round1(dbl(quality.get("avg_resolve_hours"))));
            out.setFirstSolveRate(round1(firstSolve * 100.0 / resolveSample));
        }
        out.setSlaSample(slaSample);
        out.setSlaMet(slaMet);
        out.setSlaMonthSample(slaMonthSample);
        out.setSlaMonthMet(slaMonthMet);
        if (slaSample > 0) out.setSlaRate(round1(slaMet * 100.0 / slaSample));
        if (slaMonthSample > 0) out.setSlaMonthRate(round1(slaMonthMet * 100.0 / slaMonthSample));
        return out;
    }

    private static long num(Object v) {
        return v == null ? 0L : ((Number) v).longValue();
    }

    private static double dbl(Object v) {
        return v == null ? 0D : ((Number) v).doubleValue();
    }

    /** scopeCode 逗号分隔多根拼成 org_code LIKE 'x%' 的 OR 串；空范围 fail-closed。 */
    private static String scopeSqlOf(String scopeCode) {
        if (scopeCode == null || scopeCode.isBlank()) return "org_code = '__NO_ACCESS__'";
        StringBuilder sb = new StringBuilder();
        java.util.Arrays.stream(scopeCode.split(","))
                .map(String::trim).filter(s -> !s.isEmpty())
                .map(s -> "org_code LIKE '" + s.replace("'", "''") + "%'")
                .forEach(part -> {
                    if (sb.length() > 0) sb.append(" OR ");
                    sb.append(part);
                });
        return sb.length() == 0 ? "org_code = '__NO_ACCESS__'" : sb.toString();
    }

    /**
     * 阈值拼成 SQL CASE：事项精确 → 分类 → 全局，与 SlaThresholds.resolve 同优先级。
     * 注意 CASE expr 必须至少有一个 WHEN 分支；某层无配置时整层略过，否则会生成
     * "CASE item_code ELSE ..." 这种 MySQL 语法错误。
     */
    private static String slaCaseSql(SlaThresholds t) {
        String categoryCase;
        if (t.categories.isEmpty()) {
            categoryCase = String.valueOf(t.global == null ? 0 : t.global);
        } else {
            StringBuilder cb = new StringBuilder("CASE category");
            t.categories.forEach((code, hours) -> cb.append(" WHEN '")
                    .append(code.replace("'", "''")).append("' THEN ").append(hours));
            cb.append(" ELSE ").append(t.global == null ? 0 : t.global).append(" END");
            categoryCase = cb.toString();
        }
        if (t.items.isEmpty()) return categoryCase;
        StringBuilder sb = new StringBuilder("CASE item_code");
        t.items.forEach((code, hours) -> sb.append(" WHEN '")
                .append(code.replace("'", "''")).append("' THEN ").append(hours));
        sb.append(" ELSE ").append(categoryCase).append(" END");
        return sb.toString();
    }

    @Override
    public ServiceResponses.OverviewResponse overview() {
        String scopeCode = dataScopeService.currentScopeCode();
        String accountId = currentAccountId();
        String displayName = currentDisplayName();
        String scopeSql = scopeSqlOf(scopeCode);
        String cacheKey = "overview|" + (scopeCode == null ? "" : scopeCode)
                + "|" + (accountId == null ? "" : accountId);
        long now = System.currentTimeMillis();
        DashboardCacheEntry cached = dashboardCache.get(cacheKey);
        if (cached != null && now - cached.at < DASHBOARD_CACHE_TTL_MS) {
            return (ServiceResponses.OverviewResponse) cached.value;
        }
        synchronized (this) {
            cached = dashboardCache.get(cacheKey);
            if (cached != null && now - cached.at < DASHBOARD_CACHE_TTL_MS) {
                return (ServiceResponses.OverviewResponse) cached.value;
            }
            ServiceResponses.OverviewResponse out = computeOverview(scopeSql,
                    accountId == null ? "" : accountId, displayName == null ? "" : displayName);
            dashboardCache.put(cacheKey, new DashboardCacheEntry(System.currentTimeMillis(), out));
            return out;
        }
    }

    /** 缓存 entry 复用：value 改为 Object 以同时缓存 dashboard 与 overview。 */
    private ServiceResponses.OverviewResponse computeOverview(String scopeSql, String accountId, String displayName) {
        Map<String, Object> status = ticketMapper.overviewStatus(scopeSql);
        Map<String, Object> satSummary = satisfactionMapper.overviewSummary(scopeSql);
        Map<String, Object> mine = ticketMapper.overviewMine(scopeSql, accountId, displayName);
        SlaThresholds thresholds = loadSlaThresholds();
        String slaCase = slaCaseSql(thresholds);
        // overviewOverdue 是 JOIN 查询，scopeSql 带 t. 前缀消除 org_code 歧义。
        String joinedScope = scopeSql.replace("org_code", "t.org_code");
        Map<String, Object> overdue = ticketMapper.overviewOverdue(joinedScope, slaCase);

        ServiceResponses.OverviewResponse out = new ServiceResponses.OverviewResponse();
        out.setMineAll(num(mine.get("mine_all")));
        out.setMineProgress(num(mine.get("mine_progress")));
        out.setMinePending(num(mine.get("mine_pending")));
        out.setMineDone(num(mine.get("mine_done")));
        out.setMyHandle(num(mine.get("my_handle")));
        out.setTotal(num(status.get("total")));
        out.setWaiting(num(status.get("waiting")));
        out.setProcessing(num(status.get("processing")));
        out.setPending(num(status.get("pending")));
        out.setDone(num(status.get("done")));
        out.setClosed(num(status.get("closed")));
        out.setUrgent(num(overdue.get("overdue")));
        out.setToday(num(status.get("today")));

        // 最近 48 天日聚合，一次查询派生「近 7 日」与「近 7 周」两组趋势，含无数据的 0 值。
        LocalDate today = LocalDate.now();
        Map<String, Long> daily = new HashMap<>();
        for (Map<String, Object> row : ticketMapper.overviewDaily(scopeSql, today.minusDays(48).atStartOfDay().toString())) {
            daily.put(String.valueOf(row.get("d")), num(row.get("c")));
        }
        List<ServiceResponses.LabelCount> bars = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            bars.add(new ServiceResponses.LabelCount(
                    String.format("%02d/%02d", d.getMonthValue(), d.getDayOfMonth()),
                    daily.getOrDefault(d.toString(), 0L)));
        }
        out.setWeeklyBars(bars);
        List<ServiceResponses.LabelCount> weeks = new ArrayList<>();
        for (int w = 6; w >= 0; w--) {
            LocalDate end = today.minusDays(w * 7L);
            LocalDate start = end.minusDays(6);
            long sum = 0;
            for (int d = 0; d < 7; d++) {
                sum += daily.getOrDefault(start.plusDays(d).toString(), 0L);
            }
            weeks.add(new ServiceResponses.LabelCount(
                    String.format("%02d/%02d", start.getMonthValue(), start.getDayOfMonth()), sum));
        }
        out.setWeeklyTrend(weeks);

        out.setHotServices(ticketMapper.overviewItems(scopeSql).stream()
                .map(r -> new ServiceResponses.NameCount(String.valueOf(r.get("name")), num(r.get("c"))))
                .toList());
        out.setAgentWorkload(ticketMapper.overviewHandlers(scopeSql).stream()
                .map(r -> new ServiceResponses.HandlerLoad(
                        String.valueOf(r.get("name")), num(r.get("c")), num(r.get("active"))))
                .toList());

        long ratings = num(satSummary.get("cnt"));
        long five = num(satSummary.get("five"));
        long ratedTickets = num(satSummary.get("rated_tickets"));
        out.setRatings(ratings);
        out.setScore(ratings > 0 ? String.valueOf(dbl(satSummary.get("avg_score"))) : "—");
        out.setRatedTickets(ratedTickets);
        out.setCoverage(out.getTotal() > 0 ? String.format("%.1f", ratedTickets * 100.0 / out.getTotal()) : "0.0");
        out.setFiveCount(five);
        out.setFiveRate(ratings > 0 ? String.format("%.1f", five * 100.0 / ratings) : "0.0");
        out.setBadCount(num(satSummary.get("bad")));

        Map<Long, Long> dist = new HashMap<>();
        for (Map<String, Object> row : satisfactionMapper.scoreDist(scopeSql)) {
            dist.put(num(row.get("star")), num(row.get("c")));
        }
        List<List<Object>> scoreDist = new ArrayList<>();
        for (int star = 5; star >= 1; star--) {
            long c = dist.getOrDefault((long) star, 0L);
            if (c > 0) scoreDist.add(java.util.Arrays.asList(star, ratings > 0
                    ? Double.parseDouble(String.format("%.1f", c * 100.0 / ratings)) : 0D));
        }
        out.setScoreDist(scoreDist);

        Map<String, String> grp = new HashMap<>();
        // groupScore 是 s JOIN t，两表都有 org_code，scopeSql 必须带 t. 前缀消除歧义。
        String tScope = scopeSql.replace("org_code", "t.org_code");
        for (Map<String, Object> row : satisfactionMapper.groupScore(tScope)) {
            grp.put(prefixOf(String.valueOf(row.get("grp"))), String.valueOf(row.get("avg")));
        }
        List<List<Object>> groupScore = new ArrayList<>();
        grp.forEach((k, v) -> groupScore.add(java.util.Arrays.asList(k, v)));
        out.setGroupScore(groupScore);
        return out;
    }

    /** 内部接口读配置中心的启用阈值；settings 不可用时返回空，SLA 指标保持 null 由前端显示「—」。 */
    private SlaThresholds loadSlaThresholds() {
        SlaThresholds out = new SlaThresholds();
        try {
            var resp = slaThresholdApi.list();
            if (resp == null || resp.getData() == null) return out;
            for (SlaThresholdResponse row : resp.getData()) {
                if (row == null || row.getSlaHours() == null || row.getSlaHours() <= 0) continue;
                String scope = row.getScope() == null ? "" : row.getScope().trim().toUpperCase();
                String code = row.getTargetCode() == null ? "" : row.getTargetCode().trim().toUpperCase();
                switch (scope) {
                    case "GLOBAL" -> out.global = row.getSlaHours();
                    case "CATEGORY" -> { if (!code.isEmpty()) out.categories.put(code, row.getSlaHours()); }
                    case "ITEM" -> { if (!code.isEmpty()) out.items.put(code, row.getSlaHours()); }
                    default -> { /* 未知作用域忽略 */ }
                }
            }
        } catch (Exception e) {
            log.warn("读取 SLA 阈值配置失败，本轮达标率不出数：{}", e.getMessage());
        }
        return out;
    }

    /**
     * 工单列表/详情的 SLA 展示文本：阈值与 fillQualityMetrics 同源（事项→分类→全局），
     * 响应状态取首次非申请人响应日志；未响应工单按当前时间算剩余/超时。配置缺失时留空，前端显示「—」。
     */
    private void fillSlaText(List<ServiceTicket> rows) {
        if (rows == null || rows.isEmpty()) return;
        SlaThresholds thresholds = loadSlaThresholds();
        if (thresholds.global == null && thresholds.items.isEmpty() && thresholds.categories.isEmpty()) return;
        List<Long> ids = rows.stream().map(ServiceTicket::getId).filter(Objects::nonNull).toList();
        Map<Long, List<ServiceTicketLog>> logsByTicket = new HashMap<>();
        if (!ids.isEmpty()) {
            logMapper.selectList(new LambdaQueryWrapper<ServiceTicketLog>()
                    .in(ServiceTicketLog::getTicketId, ids))
                    .forEach(row -> logsByTicket.computeIfAbsent(row.getTicketId(), k -> new ArrayList<>()).add(row));
        }
        LocalDateTime now = LocalDateTime.now();
        for (ServiceTicket ticket : rows) {
            Integer hours = thresholds.resolve(ticket);
            if (hours == null) continue;
            LocalDateTime created = ticket.getCreatedAt();
            if (created == null) continue;
            boolean terminal = TERMINAL.contains(ticket.getStatus());
            List<ServiceTicketLog> logs = logsByTicket.getOrDefault(ticket.getId(), List.of());
            LocalDateTime responded = logs.stream()
                    .filter(row -> RESPONSE_ACTIONS.contains(row.getAction()))
                    .filter(row -> !"NOTE".equals(row.getAction())
                            || !sameName(row.getOperatorName(), ticket.getApplicantName()))
                    .map(ServiceTicketLog::getCreatedAt)
                    .filter(Objects::nonNull)
                    .filter(ts -> !ts.isBefore(created))
                    .min(Comparator.naturalOrder()).orElse(null);
            long limitMinutes = hours * 60L;
            if (responded != null) {
                long used = Duration.between(created, responded).toMinutes();
                boolean met = used <= limitMinutes;
                ticket.setSlaText(hours + "h · " + (met ? "达标" : "超时"));
                ticket.setSlaOverdue(!met);
            } else if (terminal) {
                // 已结束但从未响应：不展示倒计时，避免终结工单出现「剩 Xh」。
                ticket.setSlaText(hours + "h · 未响应");
            } else {
                long used = Duration.between(created, now).toMinutes();
                if (used >= limitMinutes) {
                    ticket.setSlaText(hours + "h · 已超 " + ((used - limitMinutes) / 60 + 1) + "h");
                    ticket.setSlaOverdue(true);
                } else {
                    ticket.setSlaText(hours + "h · 剩 " + ((limitMinutes - used) / 60 + 1) + "h");
                }
            }
        }
    }

    /** 阈值解析：事项 → 分类 → 全局默认；分类名兼容字典中文名与 IT/AD/HR 编码。 */
    private static final class SlaThresholds {
        private final Map<String, Integer> items = new HashMap<>();
        private final Map<String, Integer> categories = new HashMap<>();
        private Integer global;

        private Integer resolve(ServiceTicket ticket) {
            String item = ticket.getItemCode() == null ? "" : ticket.getItemCode().trim().toUpperCase();
            Integer hours = items.get(item);
            if (hours != null) return hours;
            String category = prefixOf(ticket.getCategory() == null ? "" : ticket.getCategory().trim()).toUpperCase();
            hours = categories.get(category);
            return hours != null ? hours : global;
        }
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleApprovalResult(String bizId, boolean pass, Integer result) {
        Long id;
        // bizId 非法必须报错让 settings 感知回调失败，不能静默 return 让工单永久停在 PENDING。
        try { id = Long.valueOf(bizId); } catch (Exception e) { throw new BizException(ErrorCode.PARAM_ERROR, "审批回调 bizId 非法：" + bizId); }
        ServiceTicket row = ticketMapper.selectById(id);
        if (row == null || !"PENDING".equals(row.getStatus())) {
            log.info("工单审批回调忽略：id={} status={}", id, row == null ? "deleted" : row.getStatus());
            return;
        }
        String approvedStatus = pass ? "WAITING" : "DRAFT";
        changeStatus(row.getId(), "PENDING", approvedStatus, null);
        row.setStatus(approvedStatus);
        log(row.getId(), pass ? "APPROVED" : "REJECTED", result == null ? "" : "result=" + result);
        if (pass) {
            // 审批通过进入待受理：按分派规则自动派单（回调无登录上下文，规则组织归属按工单 org_code 判断）。
            autoAssign(row);
        }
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

    /**
     * 工单进入待受理后按分派规则自动派单。
     * <p>
     * 同一事项+部门可能配多条规则指向不同处理人（如广州 IT 同时配两人），
     * 此时取所有命中候选，结合当前在手工单负载与规则优先级择一人，避免单子总落到同一人：
     * 在手工单数升序 → 规则优先级降序 → 处理人姓名升序（稳定兜底）。无命中则保持 WAITING。
     */
    private void autoAssign(ServiceTicket row) {
        List<ServiceAssignmentRuleService.Candidate> candidates = assignmentRuleService.resolveCandidates(
                row.getItemCode(), row.getCategory(), row.getDeptName(), row.getOrgCode());
        if (candidates.isEmpty()) {
            log.info("工单未命中分派规则，保持待受理：id={} itemCode={} dept={}",
                    row.getId(), row.getItemCode(), row.getDeptName());
            return;
        }
        // 同一处理人被多条规则命中时取其最高优先级。
        Map<String, Integer> bestPriority = new HashMap<>();
        for (ServiceAssignmentRuleService.Candidate c : candidates) {
            String handler = c.handlerName() == null ? "" : c.handlerName().trim();
            if (handler.isEmpty()) continue;
            bestPriority.merge(handler, c.priority(), Math::max);
        }
        if (bestPriority.isEmpty()) return;
        // 统计各候选当前在手工单数，负载小的优先接单。
        Map<String, Long> workload = activeWorkload(bestPriority.keySet());
        String chosen = bestPriority.keySet().stream()
                .sorted(Comparator
                        .comparingLong((String h) -> workload.getOrDefault(h, 0L))
                        .thenComparing(Comparator.comparingInt((String h) -> bestPriority.get(h)).reversed())
                        .thenComparing(Comparator.naturalOrder()))
                .findFirst().orElse(null);
        if (chosen == null) return;

        try {
            changeStatus(row.getId(), "WAITING", "PROCESSING", chosen);
        } catch (BizException e) {
            // 并发：已被坐席认领/手动派单，放弃本次自动派单，不覆盖已有处理人。
            log.info("工单已被他人受理，跳过自动派单：id={} chosen={}", row.getId(), chosen);
            return;
        }
        row.setHandlerName(chosen);
        row.setStatus("PROCESSING");
        log(row.getId(), "AUTO_ASSIGN", "按分派规则自动派单至 " + chosen);
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("title", row.getTitle());
        vars.put("no", row.getNo());
        vars.put("link", detailLink(row.getId()));
        noticeSupport.sendBatchByRule("service.ticket.assigned",
                "SERVICE_TICKET", String.valueOf(row.getId()), row.getNo(), row.getApplicantName(),
                "待处理工单 · " + row.getTitle(), detailLink(row.getId()), vars);
    }

    /** 统计指定处理人当前在手工单（PROCESSING）数量，用于派单负载均衡。 */
    private Map<String, Long> activeWorkload(Set<String> handlers) {
        Map<String, Long> result = new HashMap<>();
        if (handlers == null || handlers.isEmpty()) return result;
        for (String h : handlers) {
            Long count = ticketMapper.selectCount(new LambdaQueryWrapper<ServiceTicket>()
                    .eq(ServiceTicket::getHandlerName, h)
                    .eq(ServiceTicket::getStatus, "PROCESSING"));
            result.put(h, count == null ? 0L : count);
        }
        return result;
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
        row.setDescription(ServiceHtmlSanitizer.clean(req.getDescription()));
        row.setFileIds(req.getFileIds() == null ? "" : req.getFileIds().trim());
        row.setDeptName(req.getDeptName());
        row.setHandlerName(req.getHandlerName());
        row.setExpectDate(req.getExpectDate() == null ? LocalDateTime.now().plusDays(2) : req.getExpectDate());
        row.setSourceNo(req.getSourceNo());
        if (req.getOrgCode() != null && !req.getOrgCode().isBlank()) row.setOrgCode(req.getOrgCode());
    }

    /**
     * 状态流转统一走 CAS：UPDATE ... WHERE id=? AND status=?，影响行数为 0 说明已被他人改过，
     * 直接抛「状态不支持该操作」。避免 select→判断→update 之间出现并发认领/重复解决。
     */
    private void changeStatus(Long id, String expected, String next, String handler) {
        LambdaUpdateWrapper<ServiceTicket> uw = new LambdaUpdateWrapper<ServiceTicket>()
                .eq(ServiceTicket::getId, id)
                .eq(ServiceTicket::getStatus, expected)
                .set(ServiceTicket::getStatus, next);
        if (handler != null) uw.set(ServiceTicket::getHandlerName, handler);
        if (ticketMapper.update(null, uw) == 0) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
    }

    /** 转派只改处理人，同样用当前状态 CAS，防止并发把已解决工单改派。 */
    private void changeHandler(Long id, String expectedStatus, String handler) {
        LambdaUpdateWrapper<ServiceTicket> uw = new LambdaUpdateWrapper<ServiceTicket>()
                .eq(ServiceTicket::getId, id)
                .eq(ServiceTicket::getStatus, expectedStatus)
                .set(ServiceTicket::getHandlerName, handler);
        if (ticketMapper.update(null, uw) == 0) {
            throw new BizException(ServiceErrorCode.TICKET_STATUS_INVALID);
        }
    }

    /** 当前账号的中文姓名：handlerName 存 EHR 姓名，拼音登录名在校验/查询里永远匹配不到。 */
    private String currentDisplayName() {
        Long id = AccountContext.getAccountId();
        if (id != null) {
            try {
                com.laimengchao.sso.client.dto.R<AccountUser> resp = accountApi.principal(id, PermissionCodes.APP_SERVICE);
                AccountUser user = resp != null && resp.ok() ? resp.getData() : null;
                if (user != null && user.getNickname() != null && !user.getNickname().isBlank()) {
                    return user.getNickname().trim();
                }
            } catch (Exception e) {
                log.warn("读取当前账号姓名失败 accountId={}：{}", id, e.getMessage());
            }
        }
        String username = AccountContext.getUsername();
        return username == null ? "" : username.trim();
    }

    /** 当前账号是否为工单处理人（中文姓名或历史拼音登录名）。 */
    private boolean isCurrentAgent(ServiceTicket row) {
        if (row == null || row.getHandlerName() == null || row.getHandlerName().isBlank()) return false;
        String handler = row.getHandlerName().trim().toLowerCase();
        String display = currentDisplayName().toLowerCase();
        String username = AccountContext.getUsername() == null ? "" : AccountContext.getUsername().trim().toLowerCase();
        return handler.equals(display) || (!username.isEmpty() && handler.equals(username));
    }

    private ServiceTicket require(String id) {
        if (id == null || id.isBlank()) throw new BizException(ServiceErrorCode.TICKET_NOT_FOUND);
        String key = id.trim();
        ServiceTicket row = null;
        try {
            row = ticketMapper.selectById(Long.valueOf(key));
        } catch (NumberFormatException ignored) {
            // 工单号（SD-...）会随 SPA URL query 持久化，强刷/深链进来时按 no 再查一次。
            row = ticketMapper.selectOne(new LambdaQueryWrapper<ServiceTicket>()
                    .eq(ServiceTicket::getNo, key).orderByDesc(ServiceTicket::getId).last("LIMIT 1"));
        }
        if (row == null) throw new BizException(ServiceErrorCode.TICKET_NOT_FOUND);
        return row;
    }

    private void log(Long ticketId, String action, String note) {
        log(ticketId, action, note, AccountContext.getUsername() == null ? "" : AccountContext.getUsername());
    }

    private void log(Long ticketId, String action, String note, String operatorName) {
        log(ticketId, action, note, operatorName, "");
    }

    private void log(Long ticketId, String action, String note, String operatorName, String fileIds) {
        ServiceTicketLog row = new ServiceTicketLog();
        row.setTicketId(ticketId);
        row.setAction(action);
        row.setOperatorName(operatorName == null || operatorName.isBlank() ? "" : operatorName.trim());
        row.setNote(note == null ? "" : note);
        row.setFileIds(fileIds == null ? "" : fileIds.trim());
        row.setOrgCode(scopeRoot());
        logMapper.insert(row);
    }

    private boolean isCurrentApplicant(ServiceTicket row) {
        String accountId = currentAccountId();
        return !accountId.isEmpty() && accountId.equals(row.getApplicantId() == null ? "" : row.getApplicantId().trim());
    }

    private boolean isServiceAgent() {
        return dataScopeService.hasPermission(PermissionCodes.SERVICE_TICKET_CLAIM)
                || dataScopeService.hasPermission(PermissionCodes.SERVICE_TICKET_RESOLVE);
    }

    /** 对话左右归属：优先按姓名命中申请人/处理人，存量按动作兜底。 */
    private String logRole(ServiceTicket row, ServiceTicketLog log) {
        String operator = log.getOperatorName() == null ? "" : log.getOperatorName().trim();
        if (sameName(operator, row.getApplicantName())) return "APPLICANT";
        if (sameName(operator, row.getHandlerName())) return "AGENT";
        return ("URGE".equals(log.getAction()) || "REOPEN".equals(log.getAction())) ? "APPLICANT"
                : "NOTE".equals(log.getAction()) ? "AGENT" : "SYSTEM";
    }

    private boolean sameName(String a, String b) {
        String left = a == null ? "" : a.trim().toLowerCase();
        String right = b == null ? "" : b.trim().toLowerCase();
        return !left.isEmpty() && left.equals(right);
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

    private static String prefixOf(String category) {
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
