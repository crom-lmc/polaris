package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.ReconcileRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.entity.AssetReconcile;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDisposeMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetReconcileMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetReconcileService;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.finance.client.api.VoucherApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/** 资产账实核对实现：在账原值对财务核销后固定资产科目，不阻断结账。 */
@Service
@RequiredArgsConstructor
public class AssetReconcileServiceImpl implements AssetReconcileService {

    /** 差异容差，口径确认后固定为 0.01 元，不提供关闭开关 */
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");
    private static final String DISPOSED = "DISPOSED";
    private static final String REMARK =
            "在账原值对核销后固定资产科目；原值对原值，累计折旧单列；容差 0.01 元，差异非 0 仅告警不阻断结账";

    private final AssetReconcileMapper mapper;
    private final AssetCardMapper cardMapper;
    private final AssetDisposeMapper disposeMapper;
    private final VoucherApi voucherApi;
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

        List<AssetCard> cards = cardMapper.selectList(new LambdaQueryWrapper<AssetCard>()
                .apply("org_code LIKE {0}", root + "%"));
        BigDecimal ledgerTotal = sum(cards);
        // 台账只统计在账卡片：已报废/盘亏核销的卡片不进对账基数
        BigDecimal ledgerInBook = sum(cards.stream()
                .filter(c -> !DISPOSED.equals(c.getStatus())).toList());

        // 财务侧取固定资产科目核销后余额：固定资产凭证 - 固定资产核销凭证。
        var financeResp = voucherApi.fixedAssetBalance(period, root);
        if (financeResp == null || !financeResp.ok() || financeResp.getData() == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "财务固定资产科目余额暂不可用，请稍后重试");
        }
        BigDecimal finance = financeResp.getData().setScale(2, RoundingMode.HALF_UP);

        // 处置侧只做展示调节项：仅认财务闭环成功/历史迁移的单据（FINANCE_FAILED 不进正常调节项）。
        // 核销金额以核销凭证号存在为准，清理金额以清理凭证号存在为准，避免财务未完成时虚增调节项。
        List<AssetDispose> disposed = disposeMapper.selectList(new LambdaQueryWrapper<AssetDispose>()
                .apply("org_code LIKE {0}", root + "%")
                .in(AssetDispose::getStatus, List.of("DONE", "DISPOSED"))
                .in(AssetDispose::getFinanceStatus, List.of("SUCCESS", "HISTORICAL")));
        BigDecimal writeOff = BigDecimal.ZERO;
        BigDecimal clearing = BigDecimal.ZERO;
        for (AssetDispose d : disposed) {
            // 历史单 finance_status=HISTORICAL 可能无核销凭证号，按原值兜底；新单以核销凭证号为准。
            boolean hasWriteOffVoucher = d.getWriteOffVoucherNo() != null && !d.getWriteOffVoucherNo().isBlank();
            boolean historical = "HISTORICAL".equals(d.getFinanceStatus());
            BigDecimal write = d.getWriteOffAmount();
            if (write == null || write.compareTo(BigDecimal.ZERO) <= 0) write = d.getReleasedBudget();
            if (hasWriteOffVoucher || historical) {
                writeOff = writeOff.add(write == null ? BigDecimal.ZERO : write);
            }
            String clearingNo = d.getClearingVoucherNo() != null && !d.getClearingVoucherNo().isBlank()
                    ? d.getClearingVoucherNo() : d.getVoucherNo();
            boolean hasClearingVoucher = clearingNo != null && !clearingNo.isBlank();
            if (hasClearingVoucher || historical) {
                clearing = clearing.add(d.getAmount() == null ? BigDecimal.ZERO : d.getAmount());
            }
        }
        writeOff = writeOff.setScale(2, RoundingMode.HALF_UP);
        clearing = clearing.setScale(2, RoundingMode.HALF_UP);

        BigDecimal diff = ledgerInBook.subtract(finance).setScale(2, RoundingMode.HALF_UP);
        boolean matched = diff.abs().compareTo(TOLERANCE) <= 0;

        mapper.deletePhysicalByPeriod(period, root);

        AssetReconcile row = new AssetReconcile();
        row.setId(null);
        row.setPeriod(period);
        row.setLedgerTotal(ledgerTotal);
        row.setLedgerGross(ledgerInBook);
        row.setFinanceGross(finance);
        row.setFinanceWriteOff(writeOff);
        row.setClearingNet(clearing);
        row.setDiffAmount(diff);
        row.setStatus(matched ? "DONE" : "WAITING");
        row.setRemark(REMARK);
        row.setOrgCode(root);
        mapper.insert(row);
        return row;
    }

    private BigDecimal sum(List<AssetCard> cards) {
        return cards.stream().map(AssetCard::getOriginalValue)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
