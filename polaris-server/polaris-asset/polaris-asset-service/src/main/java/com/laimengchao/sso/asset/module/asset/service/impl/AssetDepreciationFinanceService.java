package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDepreciationMapper;
import com.laimengchao.sso.asset.module.asset.support.AssetNoticeSupport;
import com.laimengchao.sso.finance.client.api.VoucherApi;
import com.laimengchao.sso.finance.client.dto.R;
import com.laimengchao.sso.finance.client.dto.VoucherPostRequest;
import com.laimengchao.sso.finance.client.dto.VoucherResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 折旧凭证闭环：审批通过后由调度扫描 FINANCE_PROCESSING 折旧单，
 * 生成计提折旧凭证（subject=累计折旧，不进 fixedAssetBalance 口径），落 POSTED 终态。
 * 幂等：凭证按 sourceType+sourceNo（财务侧 createAndPost 查重），回调按 status 幂等。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetDepreciationFinanceService {

    private static final int MAX_RETRY = 5;
    private static final String SOURCE_DEPRECIATION = "ASSET_DEPRECIATION";
    /** 累计折旧不进财务固定资产余额口径（fixedAssetBalance 只认「固定资产」「固定资产核销」），避免重复计提污染原值。 */
    private static final String SUBJECT_DEPRECIATION = "累计折旧";
    private static final String BIZ_DEPRECIATION = "asset.depreciation";

    private final AssetDepreciationMapper mapper;
    private final VoucherApi voucherApi;
    private final AssetNoticeSupport noticeSupport;

    /** 扫描并处理待生成凭证的折旧单，返回本次成功数。 */
    public int scanAndProcess() {
        List<AssetDepreciation> pending = mapper.selectList(new LambdaQueryWrapper<AssetDepreciation>()
                .eq(AssetDepreciation::getStatus, "FINANCE_PROCESSING")
                .in(AssetDepreciation::getFinanceStatus, List.of("PENDING", "FAILED"))
                .lt(AssetDepreciation::getFinanceRetryCount, MAX_RETRY)
                .orderByAsc(AssetDepreciation::getCreatedAt));
        int success = 0;
        for (AssetDepreciation e : pending) {
            try {
                if (processOne(e)) success++;
            } catch (Exception ex) {
                log.error("折旧凭证闭环处理失败 id={} card={} period={}", e.getId(), e.getCardNo(), e.getPeriod(), ex);
                markFailed(e, ex.getMessage());
            }
        }
        return success;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean processOne(AssetDepreciation e) {
        AssetDepreciation fresh = mapper.selectById(e.getId());
        if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return false;

        BigDecimal amount = fresh.getAmount() == null ? BigDecimal.ZERO : fresh.getAmount();
        String no = AssetDepreciationServiceImpl.depreciationNo(fresh);

        // 凭证：sourceType+sourceNo 幂等；金额<=0 也生成一张（计提额为0不合法，跳过直接判失败）
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("计提折旧额必须大于 0");
        }
        VoucherPostRequest req = new VoucherPostRequest();
        req.setSourceType(SOURCE_DEPRECIATION);
        req.setSourceNo(no);
        req.setSummary("资产计提折旧 · " + (fresh.getAssetName() == null ? fresh.getCardNo() : fresh.getAssetName())
                + " · " + fresh.getPeriod());
        req.setSubject(SUBJECT_DEPRECIATION);
        req.setAmount(amount);
        req.setDept(fresh.getCostCenter() == null ? "" : fresh.getCostCenter());
        req.setOrgCode(fresh.getOrgCode() == null ? "" : fresh.getOrgCode());
        R<VoucherResponse> resp = voucherApi.post(req);
        if (resp == null || !resp.ok()) {
            throw new IllegalStateException("生成折旧凭证失败：" + (resp == null ? "无响应" : resp.getMessage()));
        }
        VoucherResponse data = resp.getData();
        String voucherNo = data == null || data.getNo() == null ? "" : data.getNo();

        fresh.setStatus("POSTED");
        fresh.setFinanceStatus("SUCCESS");
        fresh.setFinanceError("");
        fresh.setFinanceProcessedAt(LocalDateTime.now());
        fresh.setVoucherNo(voucherNo);
        mapper.updateById(fresh);

        noticeSupport.send("asset.depreciation.voucher.success", fresh.getApplicantId(), BIZ_DEPRECIATION,
                String.valueOf(fresh.getId()), no, null,
                "折旧凭证已生成：" + (fresh.getAssetName() == null ? fresh.getCardNo() : fresh.getAssetName()),
                "/asset/depreciations?depreciationId=" + fresh.getId(),
                Map.of("title", fresh.getAssetName() == null ? fresh.getCardNo() : fresh.getAssetName(),
                        "no", no, "voucher", voucherNo));
        log.info("折旧凭证闭环成功 id={} no={} voucher={}", fresh.getId(), no, voucherNo);
        return true;
    }

    private void markFailed(AssetDepreciation e, String error) {
        try {
            AssetDepreciation fresh = mapper.selectById(e.getId());
            if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return;
            String msg = error == null ? "未知错误" : error;
            if (msg.length() > 480) msg = msg.substring(0, 480);
            fresh.setFinanceStatus("FAILED");
            fresh.setFinanceError(msg);
            fresh.setFinanceRetryCount((fresh.getFinanceRetryCount() == null ? 0 : fresh.getFinanceRetryCount()) + 1);
            if (fresh.getFinanceRetryCount() >= MAX_RETRY) fresh.setStatus("FINANCE_FAILED");
            mapper.updateById(fresh);
            noticeSupport.send("asset.depreciation.voucher.failed", fresh.getApplicantId(), BIZ_DEPRECIATION,
                    String.valueOf(fresh.getId()), AssetDepreciationServiceImpl.depreciationNo(fresh), null,
                    "折旧凭证生成失败：" + fresh.getCardNo(),
                    "/asset/depreciations?depreciationId=" + fresh.getId(),
                    Map.of("cardNo", fresh.getCardNo() == null ? "" : fresh.getCardNo(),
                            "period", fresh.getPeriod() == null ? "" : fresh.getPeriod(), "error", msg));
        } catch (Exception ex) {
            log.error("折旧失败态落库异常 id={}", e.getId(), ex);
        }
    }
}
