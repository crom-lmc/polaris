package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.common.BizNoService;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.TodoSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceTodo;
import com.laimengchao.sso.service.module.service.mapper.ServiceTodoMapper;
import com.laimengchao.sso.service.module.service.service.ServiceTodoService;
import com.laimengchao.sso.service.module.service.support.ServiceExtensionSupport;
import com.laimengchao.sso.service.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 服务台统一待办实现。 */
@Service
@RequiredArgsConstructor
public class ServiceTodoServiceImpl implements ServiceTodoService {

    private static final String TABLE_TODO = "svc_todo";

    private final ServiceTodoMapper mapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final ServiceExtensionSupport support;

    @Override
    public PageResult<ServiceTodo> list(String keyword, String status, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status.trim();
        LambdaQueryWrapper<ServiceTodo> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceTodo::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(ServiceTodo::getTitle, kw)
                    .or().like(ServiceTodo::getSourceNo, kw)
                    .or().like(ServiceTodo::getNo, kw));
        }
        if (st != null) {
            w.eq(ServiceTodo::getStatus, st);
        }
        w.orderByDesc(ServiceTodo::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceTodo create(TodoSaveRequest request) {
        ServiceTodo e = new ServiceTodo();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(TABLE_TODO));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        return e;
    }
}
