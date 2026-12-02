package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetTransfer;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetTransferMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetTransferService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 资产调拨实现。 */
@Service
@RequiredArgsConstructor
public class AssetTransferServiceImpl implements AssetTransferService {

    private final AssetTransferMapper mapper;
    private final AssetCardMapper cardMapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;

    @Override
    public PageResult<AssetTransfer> list(String keyword, String status, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status.trim();
        LambdaQueryWrapper<AssetTransfer> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetTransfer::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetTransfer::getNo, kw)
                    .or().like(AssetTransfer::getCardNo, kw)
                    .or().like(AssetTransfer::getToDept, kw));
        }
        if (st != null) {
            w.eq(AssetTransfer::getStatus, st);
        }
        w.orderByDesc(AssetTransfer::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetTransfer create(TransferSaveRequest request) {
        AssetTransfer e = new AssetTransfer();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_TRANSFER));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        applyCard(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetTransfer update(String id, TransferSaveRequest request) {
        AssetTransfer old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        AssetTransfer e = new AssetTransfer();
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
        support.softDelete(mapper, id, AssetTransfer::getOrgCode);
    }

    private void applyCard(AssetTransfer e) {
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, e.getCardNo() == null ? "" : e.getCardNo().trim())
                .last("limit 1"));
        if (card == null) {
            return;
        }
        card.setDeptName(e.getToDept());
        card.setCustodian(e.getCustodian());
        cardMapper.updateById(card);
    }
}
