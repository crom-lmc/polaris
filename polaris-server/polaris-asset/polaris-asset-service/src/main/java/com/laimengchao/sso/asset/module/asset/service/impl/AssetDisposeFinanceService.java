package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDisposeMapper;
import com.laimengchao.sso.asset.module.asset.support.AssetNoticeSupport;
import com.laimengchao.sso.finance.client.api.BudgetApi;
import com.laimengchao.sso.finance.client.api.VoucherApi;
import com.laimengchao.sso.finance.client.dto.BudgetOccupyRequest;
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
 * 报废财务闭环：审批通过后由调度扫描 FINANCE_PROCESSING 单据，
 * 依次生成固定资产核销凭证、清理凭证、释放预算；三步都成功后才置 DISPOSED 并把卡片置已报废。
 * 幂等：凭证按 sourceType+sourceNo（财务侧），预算按 bizType+bizNo（流水表），回调本身按 status 幂等。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetDisposeFinanceService {

    private static final int MAX_RETRY = 5;
    private static final String SOURCE_WRITE_OFF = "ASSET_FIXED_WRITE_OFF";
    private static final String SOURCE_CLEAR = "ASSET_CLEAR";
    private static final String SUBJECT_WRITE_OFF = "固定资产核销";
    private static final String SUBJECT_CLEAR = "固定资产清理";
    private static final String BIZ_TYPE = "ASSET_DISPOSE";
    private static final String BIZ_DISPOSE = "asset.dispose";

    private final AssetDisposeMapper mapper;
    private final VoucherApi voucherApi;
    private final BudgetApi budgetApi;
    private final AssetDisposeServiceImpl disposeService;
    private final AssetNoticeSupport noticeSupport;

    /** 扫描并处理待财务闭环的报废单，返回本次成功数。 */
    public int scanAndProcess() {
        List<AssetDispose> pending = mapper.selectList(new LambdaQueryWrapper<AssetDispose>()
                .eq(AssetDispose::getStatus, "FINANCE_PROCESSING")
                .in(AssetDispose::getFinanceStatus, List.of("PENDING", "FAILED"))
                .lt(AssetDispose::getFinanceRetryCount, MAX_RETRY)
                .orderByAsc(AssetDispose::getCreatedAt));
        int success = 0;
        for (AssetDispose e : pending) {
            try {
                if (processOne(e)) success++;
            } catch (Exception ex) {
                log.error("报废财务闭环处理失败 id={} no={}", e.getId(), e.getNo(), ex);
                markFailed(e, ex.getMessage());
            }
        }
        return success;
    }

    /** 处理单张：三步全部成功才落终态。凭证/预算各自幂等，故重试安全。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean processOne(AssetDispose e) {
        // 二次确认状态，避免并发重复处理
        AssetDispose fresh = mapper.selectById(e.getId());
        if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return false;

        BigDecimal writeOff = fresh.getWriteOffAmount() != null && fresh.getWriteOffAmount().compareTo(BigDecimal.ZERO) > 0
                ? fresh.getWriteOffAmount()
                : (fresh.getOriginalValue() == null ? BigDecimal.ZERO : fresh.getOriginalValue());
        BigDecimal clearing = fresh.getAmount() == null ? BigDecimal.ZERO : fresh.getAmount();

        // 1) 固定资产核销凭证：按 sourceType+sourceNo 幂等，重复调用返回已存在凭证
        String writeOffNo = postVoucher(SOURCE_WRITE_OFF, SUBJECT_WRITE_OFF, writeOff, fresh);
        // 2) 固定资产清理凭证：subject 用「固定资产清理」，不进 fixedAssetBalance 口径
        String clearingNo = postVoucher(SOURCE_CLEAR, SUBJECT_CLEAR, clearing, fresh);
        // 3) 预算释放：按 bizType+bizNo 幂等
        releaseBudget(writeOff, fresh);

        // 三步成功 → 落终态 + 卡片报废 + 通知（同事务，卡片在 disposeService 内单独更新）
        fresh.setStatus("DISPOSED");
        fresh.setFinanceStatus("SUCCESS");
        fresh.setFinanceError("");
        fresh.setFinanceProcessedAt(LocalDateTime.now());
        fresh.setWriteOffVoucherNo(writeOffNo);
        fresh.setClearingVoucherNo(clearingNo);
        fresh.setVoucherNo(clearingNo);
        mapper.updateById(fresh);
        disposeService.markDisposed(fresh);
        noticeSupport.send("asset.dispose.finance.success", fresh.getApplicantId(), BIZ_DISPOSE,
                String.valueOf(fresh.getId()), fresh.getNo(), null,
                "报废财务处理完成：" + fresh.getNo(),
                "/asset/disposes?disposeId=" + fresh.getId(),
                Map.of("no", fresh.getNo(), "title", fresh.getAssetName() == null ? "" : fresh.getAssetName()));
        log.info("报废财务闭环成功 id={} no={} 核销={} 清理={}", fresh.getId(), fresh.getNo(), writeOffNo, clearingNo);
        return true;
    }

    /** 过账凭证，返回凭证号；财务侧按 sourceType+sourceNo 幂等。金额<=0 时跳过返回空。 */
    private String postVoucher(String sourceType, String subject, BigDecimal amount, AssetDispose e) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) return "";
        VoucherPostRequest req = new VoucherPostRequest();
        req.setSourceType(sourceType);
        req.setSourceNo(e.getNo());
        req.setSummary("资产报废-" + subject + " · " + (e.getAssetName() == null ? "" : e.getAssetName()));
        req.setSubject(subject);
        req.setAmount(amount);
        req.setDept(e.getDept() == null ? "" : e.getDept());
        req.setOrgCode(e.getOrgCode() == null ? "" : e.getOrgCode());
        R<VoucherResponse> resp = voucherApi.post(req);
        if (resp == null || !resp.ok()) {
            throw new IllegalStateException("生成凭证失败(" + subject + ")："
                    + (resp == null ? "无响应" : resp.getMessage()));
        }
        VoucherResponse data = resp.getData();
        return data == null || data.getNo() == null ? "" : data.getNo();
    }

    /**
     * 释放预算：金额<=0 跳过；bizType+bizNo 幂等。
     * 年度口径：优先用建单固化的入库年度；但财务侧历史年度预算只读（year<当前年不可改），
     * 故入库年度早于当前年时释放到当前年度（历史预算已归档，资金占用只能在当年体现），
     * budget_year 字段仍保留原始入库年度供审计与展示。
     */
    private void releaseBudget(BigDecimal amount, AssetDispose e) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) return;
        int currentYear = LocalDateTime.now().getYear();
        int releaseYear = (e.getBudgetYear() != null && e.getBudgetYear() >= currentYear)
                ? e.getBudgetYear() : currentYear;
        BudgetOccupyRequest req = new BudgetOccupyRequest();
        req.setDept(e.getDept() == null ? "" : e.getDept());
        req.setYear(releaseYear);
        req.setAmount(amount);
        req.setBizNo(e.getNo());
        req.setBizType(BIZ_TYPE);
        R<Boolean> resp = budgetApi.release(req);
        if (resp == null || !resp.ok()) {
            throw new IllegalStateException("释放预算失败："
                    + (resp == null ? "无响应" : resp.getMessage()));
        }
    }

    /** 失败：置财务失败态，累计重试次数，通知资产管理员待处理。 */
    private void markFailed(AssetDispose e, String error) {
        try {
            AssetDispose fresh = mapper.selectById(e.getId());
            if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return;
            String msg = error == null ? "未知错误" : error;
            if (msg.length() > 480) msg = msg.substring(0, 480);
            fresh.setFinanceStatus("FAILED");
            fresh.setFinanceError(msg);
            fresh.setFinanceRetryCount((fresh.getFinanceRetryCount() == null ? 0 : fresh.getFinanceRetryCount()) + 1);
            if (fresh.getFinanceRetryCount() >= MAX_RETRY) {
                fresh.setStatus("FINANCE_FAILED");
            }
            mapper.updateById(fresh);
            noticeSupport.send("asset.dispose.finance.failed", fresh.getApplicantId(), BIZ_DISPOSE,
                    String.valueOf(fresh.getId()), fresh.getNo(), null,
                    "报废财务处理失败：" + fresh.getNo(),
                    "/asset/disposes?disposeId=" + fresh.getId(),
                    Map.of("no", fresh.getNo(), "title", fresh.getAssetName() == null ? "" : fresh.getAssetName(),
                            "error", msg));
        } catch (Exception ex) {
            log.error("报废财务失败态落库异常 id={}", e.getId(), ex);
        }
    }
}
