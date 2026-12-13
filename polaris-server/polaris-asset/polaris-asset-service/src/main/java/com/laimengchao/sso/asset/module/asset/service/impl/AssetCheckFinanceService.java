package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.entity.AssetCheck;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCheckMapper;
import com.laimengchao.sso.asset.module.asset.support.AssetNoticeSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 盘点业务闭环：审批通过后由调度扫描 FINANCE_PROCESSING 盘点单，
 * 按账实结果生成盘盈/盘亏待办消息后落 DONE 终态。待办按 bizId 幂等，重试安全。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetCheckFinanceService {

    private static final int MAX_RETRY = 5;
    private static final String BIZ_CHECK = "asset.check";

    private final AssetCheckMapper mapper;
    private final AssetNoticeSupport noticeSupport;

    /** 扫描并处理待闭环的盘点单，返回本次成功数。 */
    public int scanAndProcess() {
        List<AssetCheck> pending = mapper.selectList(new LambdaQueryWrapper<AssetCheck>()
                .eq(AssetCheck::getStatus, "FINANCE_PROCESSING")
                .in(AssetCheck::getFinanceStatus, List.of("PENDING", "FAILED"))
                .lt(AssetCheck::getFinanceRetryCount, MAX_RETRY)
                .orderByAsc(AssetCheck::getCreatedAt));
        int success = 0;
        for (AssetCheck e : pending) {
            try {
                if (processOne(e)) success++;
            } catch (Exception ex) {
                log.error("盘点业务闭环处理失败 id={} no={}", e.getId(), e.getNo(), ex);
                markFailed(e, ex.getMessage());
            }
        }
        return success;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean processOne(AssetCheck e) {
        AssetCheck fresh = mapper.selectById(e.getId());
        if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return false;

        int profit = fresh.getProfitCount() == null ? 0 : fresh.getProfitCount();
        int loss = fresh.getLossCount() == null ? 0 : fresh.getLossCount();

        // 盘盈/盘亏待办：ruleCode 已注册，发送失败不回滚主流程（AssetNoticeSupport 内部吞异常）
        if (loss > 0) {
            noticeSupport.send("asset.check.loss.todo", fresh.getApplicantId(), BIZ_CHECK,
                    String.valueOf(fresh.getId()), fresh.getNo(), null,
                    "盘亏待处置：" + fresh.getNo(),
                    "/asset/checks?checkId=" + fresh.getId(),
                    Map.of("no", fresh.getNo(), "title", fresh.getCheckName() == null ? "" : fresh.getCheckName(),
                            "loss", String.valueOf(loss)));
            fresh.setLossTodo("PENDING");
        } else if (profit > 0) {
            // 盘盈无独立处置流程，随完成消息一并告知，不额外建待办
            fresh.setLossTodo("NONE");
        } else {
            fresh.setLossTodo("NONE");
        }

        fresh.setStatus("DONE");
        fresh.setFinanceStatus("SUCCESS");
        fresh.setFinanceError("");
        fresh.setFinanceProcessedAt(LocalDateTime.now());
        mapper.updateById(fresh);

        noticeSupport.send("asset.check.loop.success", fresh.getApplicantId(), BIZ_CHECK,
                String.valueOf(fresh.getId()), fresh.getNo(), null,
                "盘点处理完成：" + fresh.getNo(),
                "/asset/checks?checkId=" + fresh.getId(),
                Map.of("no", fresh.getNo(), "title", fresh.getCheckName() == null ? "" : fresh.getCheckName()));
        log.info("盘点业务闭环成功 id={} no={} 盘盈={} 盘亏={}", fresh.getId(), fresh.getNo(), profit, loss);
        return true;
    }

    private void markFailed(AssetCheck e, String error) {
        try {
            AssetCheck fresh = mapper.selectById(e.getId());
            if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return;
            String msg = error == null ? "未知错误" : error;
            if (msg.length() > 480) msg = msg.substring(0, 480);
            fresh.setFinanceStatus("FAILED");
            fresh.setFinanceError(msg);
            fresh.setFinanceRetryCount((fresh.getFinanceRetryCount() == null ? 0 : fresh.getFinanceRetryCount()) + 1);
            if (fresh.getFinanceRetryCount() >= MAX_RETRY) fresh.setStatus("FINANCE_FAILED");
            mapper.updateById(fresh);
        } catch (Exception ex) {
            log.error("盘点失败态落库异常 id={}", e.getId(), ex);
        }
    }
}
