package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DepreciationSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDepreciationMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetDepreciationService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 资产折旧明细实现。 */
@Service
@RequiredArgsConstructor
public class AssetDepreciationServiceImpl implements AssetDepreciationService {

    private static final BigDecimal DEFAULT_RESIDUAL_RATE = new BigDecimal("5");
    private static final int DEFAULT_DEP_MONTHS = 60;
    private static final String DEFAULT_SUBJECT = "固定资产";

    private final AssetDepreciationMapper mapper;
    private final AssetCardMapper cardMapper;
    private final DataScopeService dataScopeService;
    private final AssetExtensionSupport support;

    @Override
    public PageResult<AssetDepreciation> list(String keyword, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<AssetDepreciation> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetDepreciation::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetDepreciation::getCardNo, kw)
                    .or().like(AssetDepreciation::getAssetName, kw)
                    .or().like(AssetDepreciation::getPeriod, kw)
                    .or().like(AssetDepreciation::getVoucherNo, kw));
        }
        w.orderByDesc(AssetDepreciation::getPeriod).orderByDesc(AssetDepreciation::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDepreciation create(DepreciationSaveRequest request) {
        if (request == null || request.getCardNo() == null || request.getCardNo().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择资产编号");
        }
        if (request.getPeriod() == null || request.getPeriod().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择会计期间");
        }
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, request.getCardNo().trim()));
        if (card == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "资产卡片不存在或已删除");
        }
        if ("DISPOSED".equals(card.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "已报废资产不再计提折旧");
        }
        dataScopeService.assertCanAccessOrg(card.getOrgCode());
        long exists = mapper.selectCount(new LambdaQueryWrapper<AssetDepreciation>()
                .eq(AssetDepreciation::getCardNo, card.getAssetNo())
                .eq(AssetDepreciation::getPeriod, request.getPeriod().trim()));
        if (exists > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该资产在所选期间已存在折旧明细");
        }

        AssetDepreciation e = new AssetDepreciation();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setCardNo(card.getAssetNo());
        e.setAssetName(valueOr(request.getAssetName(), card.getName()));
        e.setSpec(valueOr(request.getSpec(), card.getSpec()));
        e.setOriginalValue(request.getOriginalValue() != null ? request.getOriginalValue() : card.getOriginalValue());
        BigDecimal rate = request.getResidualRate() != null ? request.getResidualRate() : DEFAULT_RESIDUAL_RATE;
        Integer months = request.getDepMonths() != null && request.getDepMonths() > 0
                ? request.getDepMonths() : DEFAULT_DEP_MONTHS;
        e.setResidualRate(rate);
        e.setDepMonths(months);
        e.setSubject(valueOr(request.getSubject(), DEFAULT_SUBJECT));
        e.setCostCenter(valueOr(request.getCostCenter(), card.getDeptName()));
        BigDecimal original = e.getOriginalValue() == null ? BigDecimal.ZERO : e.getOriginalValue();
        BigDecimal amount = request.getAmount() != null ? request.getAmount()
                : original.multiply(BigDecimal.ONE.subtract(rate.divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)))
                        .divide(new BigDecimal(months), 2, RoundingMode.HALF_UP);
        e.setAmount(amount);
        e.setOrgCode(valueOr(request.getOrgCode(), card.getOrgCode()));
        if (e.getOrgCode() == null || e.getOrgCode().isBlank()) {
            e.setOrgCode(support.resolveOrg(null));
        }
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
        e.setCardNo(old.getCardNo());
        e.setAssetName(valueOr(request.getAssetName(), old.getAssetName()));
        e.setSpec(valueOr(request.getSpec(), old.getSpec()));
        e.setOriginalValue(request.getOriginalValue() != null ? request.getOriginalValue() : old.getOriginalValue());
        e.setResidualRate(request.getResidualRate() != null ? request.getResidualRate() : old.getResidualRate());
        e.setDepMonths(request.getDepMonths() != null && request.getDepMonths() > 0
                ? request.getDepMonths() : old.getDepMonths());
        e.setCostCenter(valueOr(request.getCostCenter(), old.getCostCenter()));
        e.setSubject(valueOr(request.getSubject(), old.getSubject()));
        e.setOrgCode(support.keepOrg(request.getOrgCode(), old.getOrgCode()));
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, AssetDepreciation::getOrgCode);
    }

    private static String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
