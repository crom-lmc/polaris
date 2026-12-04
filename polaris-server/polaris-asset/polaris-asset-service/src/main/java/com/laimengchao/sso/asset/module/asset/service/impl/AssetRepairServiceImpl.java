package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.RepairSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetRepair;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetRepairMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetRepairService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 资产维修实现。 */
@Service
@RequiredArgsConstructor
public class AssetRepairServiceImpl implements AssetRepairService {

    private final AssetRepairMapper mapper;
    private final AssetCardMapper cardMapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;

    @Override
    public PageResult<AssetRepair> list(String keyword, String status, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status.trim();
        LambdaQueryWrapper<AssetRepair> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetRepair::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetRepair::getNo, kw)
                    .or().like(AssetRepair::getCardNo, kw)
                    .or().like(AssetRepair::getFault, kw)
                    .or().like(AssetRepair::getApprovalInstanceId, kw));
        }
        if (st != null) {
            w.eq(AssetRepair::getStatus, st);
        }
        w.orderByDesc(AssetRepair::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetRepair create(RepairSaveRequest request) {
        AssetRepair e = new AssetRepair();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_REPAIR));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        mapper.insert(e);
        applyCard(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetRepair update(String id, RepairSaveRequest request) {
        AssetRepair old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        AssetRepair e = new AssetRepair();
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
        support.softDelete(mapper, id, AssetRepair::getOrgCode);
    }

    private void applyCard(AssetRepair e) {
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, e.getCardNo() == null ? "" : e.getCardNo().trim())
                .last("limit 1"));
        if (card == null) {
            return;
        }
        card.setStatus("DONE".equals(e.getStatus()) ? "IDLE" : "REPAIR");
        cardMapper.updateById(card);
    }
}
