package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.ReconcileRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetReconcile;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetReconcileMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetReconcileService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** 资产账实核对实现。 */
@Service
@RequiredArgsConstructor
public class AssetReconcileServiceImpl implements AssetReconcileService {

    private final AssetReconcileMapper mapper;
    private final AssetCardMapper cardMapper;
    private final DataScopeService dataScopeService;
    private final AssetExtensionSupport support;

    @Override
    public PageResult<AssetReconcile> list(String keyword, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<AssetReconcile> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetReconcile::getOrgCode);
        if (kw != null) {
            w.like(AssetReconcile::getPeriod, kw);
        }
        w.orderByDesc(AssetReconcile::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetReconcile reconcile(ReconcileRequest request) {
        String period = request == null ? null : request.getPeriod();
        if (period == null || !period.matches("\\d{4}-\\d{2}")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "会计期间格式应为 yyyy-MM");
        }
        String root = support.scopeRoot();
        if ("__NO_ACCESS__".equals(root)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无可用组织范围");
        }
        BigDecimal ledger = sumOriginal(root, false);
        BigDecimal finance = sumOriginal(root, true);
        BigDecimal diff = ledger.subtract(finance).setScale(2, RoundingMode.HALF_UP);

        LambdaQueryWrapper<AssetReconcile> old = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(old, AssetReconcile::getOrgCode);
        old.eq(AssetReconcile::getPeriod, period);
        mapper.delete(old);

        AssetReconcile row = new AssetReconcile();
        row.setId(null);
        row.setPeriod(period);
        row.setLedgerGross(ledger);
        row.setFinanceGross(finance);
        row.setDiffAmount(diff);
        row.setStatus(diff.abs().compareTo(new BigDecimal("0.01")) <= 0 ? "DONE" : "WAITING");
        row.setOrgCode(root);
        mapper.insert(row);
        return row;
    }

    /** onlyVouchered=true 只统计已登记固定资产凭证（voucher_no 非空）的卡片。 */
    private BigDecimal sumOriginal(String root, boolean onlyVouchered) {
        LambdaQueryWrapper<AssetCard> w = new LambdaQueryWrapper<>();
        w.apply("org_code LIKE {0}", root + "%");
        if (onlyVouchered) {
            w.isNotNull(AssetCard::getVoucherNo).ne(AssetCard::getVoucherNo, "");
        }
        List<AssetCard> cards = cardMapper.selectList(w);
        return cards.stream().map(AssetCard::getOriginalValue)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
