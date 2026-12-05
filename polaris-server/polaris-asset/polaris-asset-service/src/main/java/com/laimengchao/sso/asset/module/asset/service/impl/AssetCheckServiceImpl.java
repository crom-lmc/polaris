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
            w.and(i -> i.like(AssetCheck::getNo, kw).or().like(AssetCheck::getCheckName, kw)
                    .or().like(AssetCheck::getScope, kw).or().like(AssetCheck::getChecker, kw));
        }
        w.orderByDesc(AssetCheck::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck create(CheckSaveRequest request) {
        validate(request);
        AssetCheck e = new AssetCheck();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_CHECK));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        applyDerived(e);
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck update(String id, CheckSaveRequest request) {
        validate(request);
        AssetCheck old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        AssetCheck e = new AssetCheck();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setNo(old.getNo());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        applyDerived(e);
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, AssetCheck::getOrgCode);
    }

    private void validate(CheckSaveRequest request) {
        if (request.getCheckName() == null || request.getCheckName().isBlank()) {
            throw new IllegalArgumentException("请填写盘点名称");
        }
        if (request.getPlanCount() == null || request.getPlanCount() < 0) {
            throw new IllegalArgumentException("应盘数必须大于或等于 0");
        }
        if (request.getActualCount() == null || request.getActualCount() < 0) {
            throw new IllegalArgumentException("实盘数必须大于或等于 0");
        }
    }

    /** 盘盈/盘亏与状态服务端按应盘数、实盘数重算，不接受前端传入，避免与展示口径不一致。 */
    private void applyDerived(AssetCheck e) {
        int plan = e.getPlanCount() == null ? 0 : e.getPlanCount();
        int actual = e.getActualCount() == null ? 0 : e.getActualCount();
        e.setPlanCount(plan);
        e.setActualCount(actual);
        e.setProfitCount(Math.max(actual - plan, 0));
        e.setLossCount(Math.max(plan - actual, 0));
        // 状态随账实结果自动变化：未录入→进行中，账实相符→已完成，有盘盈/盘亏→待复盘。
        if (plan == 0 && actual == 0) {
            e.setStatus("PROCESSING");
        } else if (plan == actual) {
            e.setStatus("DONE");
        } else {
            e.setStatus("RECHECK");
        }
    }
}
