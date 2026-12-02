package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.AssignmentRuleSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceAssignmentRule;
import com.laimengchao.sso.service.module.service.mapper.ServiceAssignmentRuleMapper;
import com.laimengchao.sso.service.module.service.service.ServiceAssignmentRuleService;
import com.laimengchao.sso.service.module.service.support.ServiceExtensionSupport;
import com.laimengchao.sso.service.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 服务台分派规则实现。 */
@Service
@RequiredArgsConstructor
public class ServiceAssignmentRuleServiceImpl implements ServiceAssignmentRuleService {

    private final ServiceAssignmentRuleMapper mapper;
    private final DataScopeService dataScopeService;
    private final ServiceExtensionSupport support;

    @Override
    public PageResult<ServiceAssignmentRule> list(String keyword, String status, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<ServiceAssignmentRule> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceAssignmentRule::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(ServiceAssignmentRule::getName, kw)
                    .or().like(ServiceAssignmentRule::getItemCode, kw));
        }
        w.orderByDesc(ServiceAssignmentRule::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceAssignmentRule create(AssignmentRuleSaveRequest request) {
        ServiceAssignmentRule e = new ServiceAssignmentRule();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceAssignmentRule update(String id, AssignmentRuleSaveRequest request) {
        ServiceAssignmentRule old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        ServiceAssignmentRule e = new ServiceAssignmentRule();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, ServiceAssignmentRule::getOrgCode);
    }

    @Override
    public String resolveHandler(String itemCode) {
        if (itemCode == null || itemCode.isBlank()) {
            return "";
        }
        LambdaQueryWrapper<ServiceAssignmentRule> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceAssignmentRule::getOrgCode);
        w.eq(ServiceAssignmentRule::getItemCode, itemCode.trim())
                .eq(ServiceAssignmentRule::getEnabled, 1)
                .orderByDesc(ServiceAssignmentRule::getPriority)
                .last("limit 1");
        ServiceAssignmentRule row = mapper.selectOne(w);
        return row == null || row.getHandlerName() == null ? "" : row.getHandlerName();
    }
}
