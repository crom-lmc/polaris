package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DepreciationSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDepreciationMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetDepreciationService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 资产折旧明细实现。 */
@Service
@RequiredArgsConstructor
public class AssetDepreciationServiceImpl implements AssetDepreciationService {

    private final AssetDepreciationMapper mapper;
    private final DataScopeService dataScopeService;
    private final AssetExtensionSupport support;

    @Override
    public PageResult<AssetDepreciation> list(String keyword, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<AssetDepreciation> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetDepreciation::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetDepreciation::getCardNo, kw)
                    .or().like(AssetDepreciation::getPeriod, kw));
        }
        w.orderByDesc(AssetDepreciation::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDepreciation create(DepreciationSaveRequest request) {
        AssetDepreciation e = new AssetDepreciation();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDepreciation update(String id, DepreciationSaveRequest request) {
        AssetDepreciation old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        AssetDepreciation e = new AssetDepreciation();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, AssetDepreciation::getOrgCode);
    }
}
