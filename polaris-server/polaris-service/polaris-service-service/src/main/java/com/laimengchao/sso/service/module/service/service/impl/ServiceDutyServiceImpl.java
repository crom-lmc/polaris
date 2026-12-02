package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.DutySaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceDuty;
import com.laimengchao.sso.service.module.service.mapper.ServiceDutyMapper;
import com.laimengchao.sso.service.module.service.service.ServiceDutyService;
import com.laimengchao.sso.service.module.service.support.ServiceExtensionSupport;
import com.laimengchao.sso.service.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 服务台值班排班实现。 */
@Service
@RequiredArgsConstructor
public class ServiceDutyServiceImpl implements ServiceDutyService {

    private final ServiceDutyMapper mapper;
    private final DataScopeService dataScopeService;
    private final ServiceExtensionSupport support;

    @Override
    public PageResult<ServiceDuty> list(String keyword, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<ServiceDuty> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceDuty::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(ServiceDuty::getHandlerName, kw)
                    .or().like(ServiceDuty::getBackupName, kw)
                    .or().like(ServiceDuty::getTeamName, kw));
        }
        w.orderByDesc(ServiceDuty::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceDuty create(DutySaveRequest request) {
        ServiceDuty e = new ServiceDuty();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceDuty update(String id, DutySaveRequest request) {
        ServiceDuty old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        ServiceDuty e = new ServiceDuty();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, ServiceDuty::getOrgCode);
    }
}
