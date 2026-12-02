package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.CheckSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCheck;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCheckMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetCheckService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 资产盘点实现。 */
@Service
@RequiredArgsConstructor
public class AssetCheckServiceImpl implements AssetCheckService {

    private final AssetCheckMapper mapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;

    @Override
    public PageResult<AssetCheck> list(String keyword, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<AssetCheck> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetCheck::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetCheck::getNo, kw).or().like(AssetCheck::getCheckName, kw));
        }
        w.orderByDesc(AssetCheck::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck create(CheckSaveRequest request) {
        AssetCheck e = new AssetCheck();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_CHECK));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck update(String id, CheckSaveRequest request) {
        AssetCheck old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        AssetCheck e = new AssetCheck();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setNo(old.getNo());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, AssetCheck::getOrgCode);
    }
}
