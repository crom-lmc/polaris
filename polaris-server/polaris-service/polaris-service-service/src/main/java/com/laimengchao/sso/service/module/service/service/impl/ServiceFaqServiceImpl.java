package com.laimengchao.sso.service.module.service.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests.FaqSaveRequest;
import com.laimengchao.sso.service.module.service.entity.ServiceFaq;
import com.laimengchao.sso.service.module.service.mapper.ServiceFaqMapper;
import com.laimengchao.sso.service.module.service.service.ServiceFaqService;
import com.laimengchao.sso.service.module.service.support.ServiceExtensionSupport;
import com.laimengchao.sso.service.security.DataScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 服务台 FAQ 实现。 */
@Service
@RequiredArgsConstructor
public class ServiceFaqServiceImpl implements ServiceFaqService {

    private final ServiceFaqMapper mapper;
    private final DataScopeService dataScopeService;
    private final ServiceExtensionSupport support;

    @Override
    public PageResult<ServiceFaq> list(String keyword, Integer featured, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<ServiceFaq> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, ServiceFaq::getOrgCode);
        // 前台只展示启用条目，停用的 FAQ 不再出现在知识自助页。
        w.eq(ServiceFaq::getEnabled, 1);
        // featured 可选：0/1 时按常见/长尾过滤，null 时返回全部（搜索场景覆盖长尾）。
        w.eq(featured != null, ServiceFaq::getFeatured, featured);
        if (kw != null) {
            w.and(i -> i.like(ServiceFaq::getQuestion, kw)
                    .or().like(ServiceFaq::getAnswer, kw)
                    .or().like(ServiceFaq::getItemCode, kw));
        }
        w.orderByDesc(ServiceFaq::getFeatured).orderByDesc(ServiceFaq::getHelpCount);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceFaq create(FaqSaveRequest request) {
        ServiceFaq e = new ServiceFaq();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ServiceFaq update(String id, FaqSaveRequest request) {
        ServiceFaq old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        ServiceFaq e = new ServiceFaq();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void help(String id) {
        ServiceFaq row = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        // SQL 侧自增，避免「先读后写」在并发点击时互相覆盖。
        mapper.update(null, new LambdaUpdateWrapper<ServiceFaq>()
                .eq(ServiceFaq::getId, row.getId())
                .setSql("help_count = IFNULL(help_count, 0) + 1"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, ServiceFaq::getOrgCode);
    }
}
