package com.laimengchao.sso.ehr.module.payroll.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.ehr.module.payroll.entity.Payroll;
import com.laimengchao.sso.ehr.module.payroll.entity.PayrollItem;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollItemMapper;
import com.laimengchao.sso.ehr.module.payroll.mapper.PayrollMapper;
import com.laimengchao.sso.finance.client.api.PayableApi;
import com.laimengchao.sso.finance.client.api.PaymentApi;
import com.laimengchao.sso.finance.client.api.VoucherApi;
import com.laimengchao.sso.finance.client.dto.PayableCreateRequest;
import com.laimengchao.sso.finance.client.dto.PayableResponse;
import com.laimengchao.sso.finance.client.dto.PaymentResponse;
import com.laimengchao.sso.finance.client.dto.PayrollPaymentRequest;
import com.laimengchao.sso.finance.client.dto.R;
import com.laimengchao.sso.finance.client.dto.VoucherPostRequest;
import com.laimengchao.sso.finance.client.dto.VoucherResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * 发薪财务闭环：审批通过后调度扫描 FINANCE_PROCESSING 单据，
 * 依次生成应付单 → 付款单 → 工资费用凭证 + 社保费用凭证，回写四单号后置 PAID。
 * 幂等：应付 source_no / 付款 source_doc_no / 凭证 sourceType+sourceNo 均以薪资单号为键；回调按 status 幂等。
 * 失败重试 ≤5 次，超过置 FINANCE_FAILED + 失败消息；范式复用资产 AssetDepreciationFinanceService。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EhrPayrollFinanceService {

    private static final int MAX_RETRY = 5;
    private static final String SOURCE_WAGE = "HR_PAYROLL_WAGE";
    private static final String SOURCE_SS = "HR_PAYROLL_SS";
    private static final String SUBJECT_WAGE = "工资费用";
    private static final String SUBJECT_SS = "社保费用";
    private static final String BIZ_RESULT = "ehr.payroll.result";

    private final PayrollMapper mapper;
    private final PayrollItemMapper itemMapper;
    private final PayableApi payableApi;
    private final PaymentApi paymentApi;
    private final VoucherApi voucherApi;
    private final PayrollNoticeSupport noticeSupport;

    /** 扫描并处理待财务处理的发薪单，返回本次成功数。 */
    public int scanAndProcess() {
        List<Payroll> pending = mapper.selectList(new LambdaQueryWrapper<Payroll>()
                .eq(Payroll::getStatus, "FINANCE_PROCESSING")
                .in(Payroll::getFinanceStatus, List.of("PENDING", "FAILED"))
                .lt(Payroll::getFinanceRetryCount, MAX_RETRY)
                .orderByAsc(Payroll::getCreatedAt));
        int success = 0;
        for (Payroll p : pending) {
            try {
                if (processOne(p)) success++;
            } catch (Exception ex) {
                log.error("发薪财务闭环处理失败 id={} no={}", p.getId(), p.getNo(), ex);
                markFailed(p, ex.getMessage());
            }
        }
        return success;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean processOne(Payroll p) {
        Payroll fresh = mapper.selectById(p.getId());
        if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return false;

        String no = fresh.getNo();
        BigDecimal net = nvl(fresh.getTotalNet());
        BigDecimal social = sumSocial(fresh.getId());
        BigDecimal wageAmount = nvl(fresh.getTotalGross()).subtract(social);
        String summary = "薪资发放 · " + nvl(fresh.getPeriod()) + " · " + nvl(fresh.getTitle());

        // 1) 应付单（source_no = 薪资单号幂等）
        PayableCreateRequest payableReq = new PayableCreateRequest();
        payableReq.setContractNo(no);
        payableReq.setParty("薪资-" + nvl(fresh.getApplicantName()));
        payableReq.setAmount(nvl(fresh.getTotalGross()));
        payableReq.setDueDate(null);
        payableReq.setSummary(summary);
        payableReq.setOrgCode(fresh.getOrgCode());
        R<PayableResponse> payableResp = payableApi.create(payableReq);
        if (payableResp == null || !payableResp.ok()) {
            throw new IllegalStateException("生成应付单失败：" + (payableResp == null ? "无响应" : payableResp.getMessage()));
        }
        String payableNo = payableResp.getData() == null ? "" : nvl(payableResp.getData().getNo());

        // 2) 付款单（source_doc_no = 薪资单号幂等）
        PayrollPaymentRequest paymentReq = new PayrollPaymentRequest();
        paymentReq.setNo(no);
        paymentReq.setParty("薪资-" + nvl(fresh.getPeriod()));
        paymentReq.setAmount(net);
        paymentReq.setDueDate(null);
        paymentReq.setSummary(summary);
        paymentReq.setOrgCode(fresh.getOrgCode());
        paymentReq.setSourceDocNo(no);
        R<PaymentResponse> paymentResp = paymentApi.createPayroll(paymentReq);
        if (paymentResp == null || !paymentResp.ok()) {
            throw new IllegalStateException("生成付款单失败：" + (paymentResp == null ? "无响应" : paymentResp.getMessage()));
        }
        String paymentNo = paymentResp.getData() == null ? "" : nvl(paymentResp.getData().getNo());

        // 3a) 工资费用凭证
        String wageNo = postVoucher(SOURCE_WAGE, SUBJECT_WAGE, no, summary + " · 工资费用", wageAmount, fresh);
        // 3b) 社保费用凭证（社保为 0 也生成一张，保持口径一致）
        String ssNo = postVoucher(SOURCE_SS, SUBJECT_SS, no, summary + " · 社保费用", social, fresh);

        // 4) 回写四单号 + 置 PAID
        fresh.setStatus("PAID");
        fresh.setFinanceStatus("SUCCESS");
        fresh.setFinanceError("");
        fresh.setFinanceProcessedAt(LocalDateTime.now());
        fresh.setPayableNo(payableNo);
        fresh.setPaymentNo(paymentNo);
        fresh.setVoucherNo(wageNo);
        fresh.setVoucherSsNo(ssNo);
        mapper.updateById(fresh);
        itemMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PayrollItem>()
                .eq(PayrollItem::getPayrollId, fresh.getId()).set(PayrollItem::getPaymentStatus, "PAID"));

        noticeSupport.result(PayrollNoticeSupport.RULE_PAID, BIZ_RESULT,
                fresh.getApplicantId(), fresh.getId(), no, fresh.getTitle(),
                "薪资核算单「" + nvl(fresh.getTitle()) + "」（" + no + "）已完成发放，应付/付款/凭证已生成。", null);
        // 兜底置读该单的「薪资核算单待办」：审批回调可能因时序/ bizId 口径未置读，发薪完成时再关一次
        noticeSupport.handled(String.valueOf(fresh.getId()));
        // 全员消息：XX月薪资已发放，请查收
        noticeSupport.paidAll(fresh.getPeriod(), no);
        log.info("发薪财务闭环成功 id={} no={} payable={} payment={} wageVoucher={} ssVoucher={}",
                fresh.getId(), no, payableNo, paymentNo, wageNo, ssNo);
        return true;
    }

    private String postVoucher(String sourceType, String subject, String no, String summary,
                               BigDecimal amount, Payroll p) {
        VoucherPostRequest req = new VoucherPostRequest();
        req.setSourceType(sourceType);
        req.setSourceNo(no);
        req.setSummary(summary);
        req.setSubject(subject);
        req.setAmount(amount);
        req.setDept(nvl(p.getDept()));
        req.setOrgCode(nvl(p.getOrgCode()));
        R<VoucherResponse> resp = voucherApi.post(req);
        if (resp == null || !resp.ok()) {
            throw new IllegalStateException("生成" + subject + "凭证失败：" + (resp == null ? "无响应" : resp.getMessage()));
        }
        return resp.getData() == null ? "" : nvl(resp.getData().getNo());
    }

    private BigDecimal sumSocial(Long payrollId) {
        List<PayrollItem> items = itemMapper.selectList(new LambdaQueryWrapper<PayrollItem>()
                .eq(PayrollItem::getPayrollId, payrollId));
        BigDecimal sum = BigDecimal.ZERO;
        for (PayrollItem i : items) sum = sum.add(nvl(i.getSocial()));
        return sum;
    }

    private void markFailed(Payroll p, String error) {
        try {
            Payroll fresh = mapper.selectById(p.getId());
            if (fresh == null || !"FINANCE_PROCESSING".equals(fresh.getStatus())) return;
            String msg = error == null ? "未知错误" : error;
            if (msg.length() > 480) msg = msg.substring(0, 480);
            int retry = (fresh.getFinanceRetryCount() == null ? 0 : fresh.getFinanceRetryCount()) + 1;
            fresh.setFinanceStatus("FAILED");
            fresh.setFinanceError(msg);
            fresh.setFinanceRetryCount(retry);
            if (retry >= MAX_RETRY) fresh.setStatus("FINANCE_FAILED");
            mapper.updateById(fresh);
            noticeSupport.result(PayrollNoticeSupport.RULE_FAILED, BIZ_RESULT,
                    fresh.getApplicantId(), fresh.getId(), fresh.getNo(), fresh.getTitle(),
                    "薪资核算单「" + nvl(fresh.getTitle()) + "」财务处理失败：" + msg + "。请核查后重试。", msg);
        } catch (Exception ex) {
            log.error("发薪失败态落库异常 id={}", p.getId(), ex);
        }
    }

    private static BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
