package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.SatisfactionSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceSatisfaction;
import com.laimengchao.sso.service.module.service.entity.ServiceTicket;
import com.laimengchao.sso.service.module.service.mapper.ServiceSatisfactionMapper;
import com.laimengchao.sso.service.module.service.mapper.ServiceTicketMapper;
import com.laimengchao.sso.service.module.service.service.ServiceSatisfactionService;
import com.laimengchao.sso.service.module.service.support.ServiceExtensionSupport;
import com.laimengchao.sso.service.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 服务台满意度评价实现。 */
@Service
@RequiredArgsConstructor
public class ServiceSatisfactionServiceImpl implements ServiceSatisfactionService {

    private final ServiceSatisfactionMapper mapper;
    private final ServiceTicketMapper ticketMapper;
    private final DataScopeService dataScopeService;
    private final ServiceExtensionSupport support;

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
        page.getRecords().forEach(this::fillTicketInfo);
        return page;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceSatisfaction create(SatisfactionSaveRequest request) {
        ServiceSatisfaction e = new ServiceSatisfaction();
        BeanUtils.copyProperties(request, e);
        // 请求用 String 接收雪花 ID 防前端精度丢失，此处手动转 Long 落库
        if (request.getTicketId() != null && !request.getTicketId().isBlank()) {
            e.setTicketId(Long.valueOf(request.getTicketId()));
        }
        e.setId(null);
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        fillTicketInfo(e);
        return e;
    }

    /** 前端展示 ticketNo / handlerName，库里只有 ticketId，按工单反查填充，不落库。 */
    private void fillTicketInfo(ServiceSatisfaction row) {
        if (row == null || row.getTicketId() == null) {
            return;
        }
        ServiceTicket ticket = ticketMapper.selectById(row.getTicketId());
        row.setTicketNo(ticket == null ? "" : ticket.getNo());
        row.setHandlerName(ticket == null ? "" : ticket.getHandlerName());
    }
}
