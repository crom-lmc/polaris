package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.client.api.AccountApi;
import com.laimengchao.sso.client.dto.AccountUser;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.common.ServiceErrorCode;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.SatisfactionSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceSatisfaction;
import com.laimengchao.sso.service.module.service.entity.ServiceTicket;
import com.laimengchao.sso.service.module.service.mapper.ServiceSatisfactionMapper;
import com.laimengchao.sso.service.module.service.mapper.ServiceTicketMapper;
import com.laimengchao.sso.service.module.service.service.ServiceSatisfactionService;
import com.laimengchao.sso.service.module.service.support.ServiceExtensionSupport;
import com.laimengchao.sso.service.security.DataScopeService;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 服务台满意度评价实现。 */
@Service
@RequiredArgsConstructor
public class ServiceSatisfactionServiceImpl implements ServiceSatisfactionService {

    private final ServiceSatisfactionMapper mapper;
    private final ServiceTicketMapper ticketMapper;
    private final DataScopeService dataScopeService;
    private final ServiceExtensionSupport support;
    private final AccountApi accountApi;

    /** 单个标签最长 20 字，最多 6 个，总长不超过列宽 255，非法输入直接忽略不落库。 */
    private static String normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) return "";
        Set<String> clean = new LinkedHashSet<>();
        for (String raw : tags) {
            String v = raw == null ? "" : raw.trim();
            if (!v.isEmpty() && v.length() <= 20) clean.add(v);
            if (clean.size() >= 6) break;
        }
        return String.join(",", clean);
    }

    @Override
    public PageResult<ServiceSatisfaction> list(String keyword, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<ServiceSatisfaction> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceSatisfaction::getOrgCode);
        if (kw != null) {
            w.like(ServiceSatisfaction::getRaterName, kw);
        }
        w.orderByDesc(ServiceSatisfaction::getCreatedAt);
        PageResult<ServiceSatisfaction> page = support.doList(mapper, w, current, size);
        fillTicketInfo(page.getRecords());
        return page;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceSatisfaction create(SatisfactionSaveRequest request) {
        if (request == null) throw new BizException(ErrorCode.PARAM_ERROR, "评价内容不能为空");
        // 雪花 ID 以字符串接收防精度丢失，非法值转业务码而不是 500。
        Long ticketId;
        try {
            ticketId = Long.valueOf(request.getTicketId());
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "工单 ID 非法");
        }
        Integer score = request.getScore();
        if (score == null || score < 1 || score > 5) {
            throw new BizException(ErrorCode.PARAM_ERROR, "评分必须为 1~5 星");
        }
        ServiceTicket ticket = ticketMapper.selectById(ticketId);
        if (ticket == null) throw new BizException(ServiceErrorCode.TICKET_NOT_FOUND);
        dataScopeService.assertCanAccessOrg(ticket.getOrgCode());
        if (!"CLOSED".equals(ticket.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅已完成的工单可以评价");
        }
        String accountId = AccountContext.getAccountId() == null ? "" : String.valueOf(AccountContext.getAccountId());
        if (accountId.isEmpty() || !accountId.equals(ticket.getApplicantId() == null ? "" : ticket.getApplicantId().trim())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只有发起人可以评价");
        }
        Long exists = mapper.selectCount(new LambdaQueryWrapper<ServiceSatisfaction>()
                .eq(ServiceSatisfaction::getTicketId, ticketId));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该工单已评价，请勿重复提交");
        }

        ServiceSatisfaction e = new ServiceSatisfaction();
        e.setTicketId(ticketId);
        e.setScore(score);
        e.setComment(request.getComment() == null ? "" : request.getComment().trim());
        e.setTags(normalizeTags(request.getTags()));
        // 评价人与组织都不信客户端自报：服务端按登录账号与工单归属生成。
        e.setRaterName(currentDisplayName());
        e.setOrgCode(support.resolveOrg(ticket.getOrgCode()));
        e.setId(null);
        mapper.insert(e);
        fillTicketInfo(e);
        return e;
    }

    private String currentDisplayName() {
        Long id = AccountContext.getAccountId();
        if (id != null) {
            try {
                com.laimengchao.sso.client.dto.R<AccountUser> resp = accountApi.principal(id, PermissionCodes.APP_SERVICE);
                AccountUser user = resp != null && resp.ok() ? resp.getData() : null;
                if (user != null && user.getNickname() != null && !user.getNickname().isBlank()) {
                    return user.getNickname().trim();
                }
            } catch (Exception ignored) {
                // 姓名解析失败退回登录名，不影响评价落库。
            }
        }
        return AccountContext.getUsername() == null ? "" : AccountContext.getUsername().trim();
    }

    /** 前端展示 ticketNo / handlerName，库里只有 ticketId，按工单反查填充，不落库。 */
    private void fillTicketInfo(ServiceSatisfaction row) {
        fillTicketInfo(java.util.Collections.singletonList(row));
    }

    /** 一次 IN 批量回填工单号/坐席，替代逐条 selectById 的 N+1（评价列表 200 条原本要 200 次查询）。 */
    private void fillTicketInfo(List<ServiceSatisfaction> rows) {
        if (rows == null || rows.isEmpty()) return;
        List<Long> ids = rows.stream().map(ServiceSatisfaction::getTicketId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, ServiceTicket> ticketById = new HashMap<>();
        if (!ids.isEmpty()) {
            ticketMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ServiceTicket>()
                            .in(ServiceTicket::getId, ids))
                    .forEach(t -> ticketById.put(t.getId(), t));
        }
        for (ServiceSatisfaction row : rows) {
            if (row == null) continue;
            ServiceTicket ticket = row.getTicketId() == null ? null : ticketById.get(row.getTicketId());
            // 历史脏数据可能把评价挂到组织外工单，回显前再做一次数据范围校验，不泄漏工单号/处理人。
            if (ticket != null) {
                try {
                    dataScopeService.assertCanAccessOrg(ticket.getOrgCode());
                } catch (Exception e) {
                    ticket = null;
                }
            }
            row.setTicketNo(ticket == null ? "" : ticket.getNo());
            row.setHandlerName(ticket == null ? "" : ticket.getHandlerName());
        }
    }
}
