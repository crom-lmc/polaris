package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DisposeSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDisposeMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetDisposeService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 资产报废处置实现。 */
@Service
@RequiredArgsConstructor
public class AssetDisposeServiceImpl implements AssetDisposeService {

    private final AssetDisposeMapper mapper;
    private final AssetCardMapper cardMapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;

    @Override
    public PageResult<AssetDispose> list(String keyword, String status, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status.trim();
        LambdaQueryWrapper<AssetDispose> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetDispose::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetDispose::getNo, kw)
                    .or().like(AssetDispose::getCardNo, kw)
                    .or().like(AssetDispose::getSourceCheckNo, kw));
        }
        if (st != null) {
            w.eq(AssetDispose::getStatus, st);
        }
        w.orderByDesc(AssetDispose::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDispose create(DisposeSaveRequest request) {
        AssetDispose e = new AssetDispose();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_DISPOSE));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        applyCard(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDispose update(String id, DisposeSaveRequest request) {
        AssetDispose old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        AssetDispose e = new AssetDispose();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setNo(old.getNo());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        applyCard(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, AssetDispose::getOrgCode);
    }

    private void applyCard(AssetDispose e) {
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, e.getCardNo() == null ? "" : e.getCardNo().trim())
                .last("limit 1"));
        if (card == null) {
            return;
        }
        // 卡片状态只用字典四态；报废审批中用处置单 status 表达，禁止写 WAITING/DONE 到卡片。
        boolean done = "DONE".equals(e.getStatus()) || "DISPOSED".equals(e.getStatus());
        if (done) {
            card.setStatus("DISPOSED");
            // 口径：固定资产核销原值 = 释放预算 = 卡片原值；清理凭证金额(amount)按净值单列。
            java.math.BigDecimal original = card.getOriginalValue() == null
                    ? java.math.BigDecimal.ZERO : card.getOriginalValue();
            if (e.getWriteOffAmount() == null || e.getWriteOffAmount().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                e.setWriteOffAmount(original);
            }
            if (e.getReleasedBudget() == null || e.getReleasedBudget().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                e.setReleasedBudget(original);
            }
            mapper.updateById(e);
        }
        card.setVoucherNo(e.getVoucherNo());
        cardMapper.updateById(card);
    }
}
