package com.laimengchao.sso.finance.module.finance.service.impl;

import com.laimengchao.sso.finance.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.finance.module.finance.service.ArApService;
import com.laimengchao.sso.finance.module.finance.service.VoucherService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.contract.client.api.AcceptanceApi;
import com.laimengchao.sso.contract.client.api.ContractApi;
import com.laimengchao.sso.contract.client.dto.AcceptanceResponse;
import com.laimengchao.sso.contract.client.dto.PaymentPlanOptionResponse;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.finance.common.BizNoService;
import com.laimengchao.sso.finance.common.EmbedPointService;
import com.laimengchao.sso.finance.common.FinanceErrorCode;
import com.laimengchao.sso.finance.module.finance.dto.FinanceRequests;
import com.laimengchao.sso.finance.module.finance.entity.FinArAp;
import com.laimengchao.sso.finance.module.finance.mapper.FinArApMapper;
import com.laimengchao.sso.finance.module.finance.support.CurrentUserSupport;
import com.laimengchao.sso.finance.module.finance.support.FinanceApprovalLauncher;
import com.laimengchao.sso.finance.module.finance.support.FinanceTodoSupport;
import com.laimengchao.sso.finance.module.finance.vo.FinanceVOs;
import com.laimengchao.sso.finance.security.DataScopeService;
import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 应收应付单：过账 / 核销（仅结清当前单据）/ 销售验收推应收。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArApServiceImpl implements ArApService {

    public static final String AR = "AR";
    public static final String AP = "AP";
    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String POSTED = "POSTED";
    public static final String PAID = "PAID";
    public static final String REJECTED = "REJECTED";
    /** 手工录入应收应付的审批 bizType；超金额档位多一级总经理终审 */
    public static final String BIZ_AR_AP = "finance.ar_ap";
    public static final String BIZ_AR_AP_SENIOR = "finance.ar_ap.senior";

    private final FinArApMapper arApMapper;
    private final BizNoService bizNoService;
    private final EmbedPointService embedPointService;
    private final VoucherService voucherService;
    private final DataScopeService dataScopeService;
    private final AcceptanceApi acceptanceApi;
    private final ContractApi contractApi;
    private final CurrentUserSupport currentUserSupport;
    private final com.laimengchao.sso.file.client.api.FileApi fileApi;
    private final FinanceApprovalLauncher approvalLauncher;
    private final ApprovalApi approvalApi;
    private final FinanceTodoSupport todoSupport;

    @Value("${finance.internal-base-url:http://127.0.0.1:9014}")
    private String internalBaseUrl;

    private static final long SIGN_EXPIRE_SECONDS = 900L;

    public R.Page<FinanceVOs.ArApVO> page(String type, String status, String keyword, String contractNo,
                                           LocalDate from, LocalDate to, Integer ageMin, Integer ageMax,
                                           int page, int size) {
        LambdaQueryWrapper<FinArAp> w = query(type, status, keyword, contractNo, from, to);
        applyAgeRange(w, ageMin, ageMax);
        w.orderByDesc(FinArAp::getDate).orderByDesc(FinArAp::getId);
        var p = arApMapper.selectPage(
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(Math.max(page, 1), Math.max(size, 1)), w);
        List<FinanceVOs.ArApVO> rows = new ArrayList<>();
        for (FinArAp a : p.getRecords()) {
            rows.add(toVO(a));
        }
        return R.Page.of(rows, p.getTotal());
    }

    /** 统计卡走 SQL 聚合，避免前端为了三四个数字拉 500 条完整 VO 并逐条签附件。 */
    public FinanceVOs.ArApStatsVO stats(String type, String status, String keyword, String contractNo,
                                         LocalDate from, LocalDate to, Integer ageMin, Integer ageMax) {
        String scope = dataScopeService.currentScopeCode();
        List<String> roots = new ArrayList<>();
        if (scope != null && !scope.isBlank()) {
            for (String root : scope.split(",")) {
                if (!root.isBlank()) roots.add(root.trim());
            }
        }
        Map<String, Object> row = arApMapper.stats(roots, trimmed(type), trimmed(status),
                trimmed(keyword), trimmed(contractNo), from, to, ageMin, ageMax);
        FinanceVOs.ArApStatsVO vo = new FinanceVOs.ArApStatsVO();
        vo.setArBalance(decimalOf(row.get("ar_balance")));
        vo.setApBalance(decimalOf(row.get("ap_balance")));
        vo.setOverdue(decimalOf(row.get("overdue")));
        vo.setArCount(longOf(row.get("ar_count")));
        vo.setApCount(longOf(row.get("ap_count")));
        return vo;
    }

    private static String trimmed(String v) {
        return StringUtils.hasText(v) ? v.trim() : null;
    }

    private static BigDecimal decimalOf(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(v.toString());
    }

    private static long longOf(Object v) {
        return v == null ? 0L : new BigDecimal(v.toString()).longValue();
    }

    private LambdaQueryWrapper<FinArAp> query(String type, String status, String keyword,
                                               String contractNo, LocalDate from, LocalDate to) {
        LambdaQueryWrapper<FinArAp> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, FinArAp::getOrgCode);
        w.eq(StringUtils.hasText(type), FinArAp::getType, (type == null ? null : type.trim()))
                .eq(StringUtils.hasText(status), FinArAp::getStatus, (status == null ? null : status.trim()))
                .eq(StringUtils.hasText(contractNo), FinArAp::getContractNo, (contractNo == null ? null : contractNo.trim()))
                .ge(from != null, FinArAp::getDate, from)
                .le(to != null, FinArAp::getDate, to);
        if (StringUtils.hasText(keyword)) {
            String k = keyword.trim();
            w.and(x -> x.like(FinArAp::getNo, k)
                    .or().like(FinArAp::getParty, k)
                    .or().like(FinArAp::getSummary, k)
                    .or().like(FinArAp::getContractNo, k));
        }
        return w;
    }

    /** 账龄区间筛选：与账龄分档同口径，只对有未核销余额且日期不晚于今天的单据生效 */
    private LambdaQueryWrapper<FinArAp> applyAgeRange(LambdaQueryWrapper<FinArAp> w, Integer ageMin, Integer ageMax) {
        if (ageMin == null && ageMax == null) {
            return w;
        }
        int lo = ageMin == null ? 0 : ageMin;
        w.apply("DATEDIFF(CURDATE(), `date`) >= {0}", lo)
                .apply(ageMax != null && ageMax < Integer.MAX_VALUE,
                        "DATEDIFF(CURDATE(), `date`) <= {0}", ageMax == null ? Integer.MAX_VALUE : ageMax)
                .apply("amount > COALESCE(written_off_amount, 0)")
                .le(FinArAp::getDate, LocalDate.now())
                .notIn(FinArAp::getStatus, PAID);
        return w;
    }

    public FinanceVOs.ArApVO detail(Long id) {
        FinArAp a = require(id);
        dataScopeService.assertCanAccessOrg(a.getOrgCode());
        return toVO(a);
    }

    @Transactional(rollbackFor = Exception.class)
    public FinanceVOs.ArApVO create(FinanceRequests.ArApSaveRequest req) {
        return create(req, false);
    }

    /** strict=true 用于手工建单：除摘要外全部必填；内部自动建单沿用基础校验 */
    @Transactional(rollbackFor = Exception.class)
    public FinanceVOs.ArApVO create(FinanceRequests.ArApSaveRequest req, boolean strict) {
        validate(req);
        if (strict) {
            validateStrict(req);
        }
        FinArAp a = build(req.getType(), req.getParty(), req.getAmount(), req.getContractNo(),
                req.getSubject(), req.getSummary(), req.getDate(), req.getDept(), req.getOrgCode());
        if (StringUtils.hasText(req.getPaymentPlanNo())) {
            a.setPaymentPlanNo(req.getPaymentPlanNo().trim());
        }
        a.setFileIds(normalizeFileIds(req.getFileIds()));
        a.setInvoiceNo(StringUtils.hasText(req.getInvoiceNo()) ? req.getInvoiceNo().trim() : "");
        a.setInvoiceType(StringUtils.hasText(req.getInvoiceType()) ? req.getInvoiceType().trim() : "");
        a.setCreditDays(req.getCreditDays());
        // 到期日：显式传入优先；否则按发生日期 + 账期天数派生
        LocalDate due = req.getDueDate();
        if (due == null && req.getCreditDays() != null && a.getDate() != null) {
            due = a.getDate().plusDays(req.getCreditDays());
        }
        a.setDueDate(due);
        // 手工录入落草稿，提交后走审批中心；内部自动建单（create(req)）仍直接生效
        a.setStatus(strict ? DRAFT : APPROVED);
        arApMapper.insert(a);
        // 仅手工建单生成待办，发给制单人；内部自动建单直接生效不发待办
        if (strict) {
            todoSupport.created(FinanceTodoSupport.BIZ_AR_AP, FinanceTodoSupport.RULE_AR_AP,
                    a.getId(), a.getNo(),
                    (AR.equals(a.getType()) ? "应收单 " : "应付单 ") + a.getNo(),
                    FinanceTodoSupport.PATH_AR_AP);
        }
        return toVO(a);
    }

    /** 编辑草稿 / 已驳回单据：字段与手工建单同口径，排除自身占用的计划额度 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceVOs.ArApVO update(Long id, FinanceRequests.ArApSaveRequest req) {
        FinArAp a = require(id);
        dataScopeService.assertCanAccessOrg(a.getOrgCode());
        if (!DRAFT.equals(a.getStatus()) && !REJECTED.equals(a.getStatus())) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "仅草稿或已驳回的应收应付单可编辑");
        }
        validate(req);
        validateStrict(req, id);
        applySave(a, req);
        a.setStatus(DRAFT);
        arApMapper.updateById(a);
        return toVO(a);
    }

    /** 把表单字段落到实体；单号、制单人、归属组织沿用原单不变 */
    private void applySave(FinArAp a, FinanceRequests.ArApSaveRequest req) {
        a.setType(req.getType().trim());
        a.setParty(req.getParty().trim());
        a.setAmount(req.getAmount());
        a.setContractNo(StringUtils.hasText(req.getContractNo()) ? req.getContractNo().trim() : null);
        a.setSubject(StringUtils.hasText(req.getSubject()) ? req.getSubject().trim() : "");
        a.setSummary(StringUtils.hasText(req.getSummary()) ? req.getSummary().trim() : "");
        a.setDate(req.getDate());
        a.setDept(StringUtils.hasText(req.getDept()) ? req.getDept().trim() : "");
        a.setPaymentPlanNo(StringUtils.hasText(req.getPaymentPlanNo()) ? req.getPaymentPlanNo().trim() : null);
        a.setFileIds(normalizeFileIds(req.getFileIds()));
        a.setInvoiceNo(StringUtils.hasText(req.getInvoiceNo()) ? req.getInvoiceNo().trim() : "");
        a.setInvoiceType(StringUtils.hasText(req.getInvoiceType()) ? req.getInvoiceType().trim() : "");
        a.setCreditDays(req.getCreditDays());
        LocalDate due = req.getDueDate();
        if (due == null && req.getCreditDays() != null && req.getDate() != null) {
            due = req.getDate().plusDays(req.getCreditDays());
        }
        a.setDueDate(due);
        a.setVoucherNo(null);
        a.setWrittenOffAmount(BigDecimal.ZERO);
    }

    /**
     * 提交审批：草稿 / 已驳回 → 待审批；金额超过埋点 finance.ar-ap.approval-amount 时走高级档位。
     * 先独立提交本地 PENDING，再远程发起，避免同步回调读到未提交行。
     */
    @Override
    public void submit(Long id) {
        FinArAp a = require(id);
        dataScopeService.assertCanAccessOrg(a.getOrgCode());
        if (!DRAFT.equals(a.getStatus()) && !REJECTED.equals(a.getStatus())) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "仅草稿或已驳回的应收应付单可提交");
        }
        if (hasRunningApproval(String.valueOf(a.getId()))) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "该单据存在审批中的流程，请勿重复提交");
        }
        a.setStatus(PENDING);
        arApMapper.updateById(a);
        try {
            approvalLauncher.launch(() -> buildApprovalStart(a));
        } catch (RuntimeException e) {
            // 发起失败回退到原状态，避免卡在 PENDING 不可重试
            arApMapper.update(null, new LambdaUpdateWrapper<FinArAp>()
                    .eq(FinArAp::getId, id).eq(FinArAp::getStatus, PENDING)
                    .set(FinArAp::getStatus, DRAFT));
            throw e;
        }
    }

    /** 构造应收应付审批发起请求：formData 与场景 form_schema / 审批详情字段对齐 */
    private ApprovalStartRequest buildApprovalStart(FinArAp a) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        BigDecimal amount = a.getAmount() == null ? BigDecimal.ZERO : a.getAmount();
        boolean senior = amount.compareTo(BigDecimal.valueOf(embedPointService.arApApprovalAmount())) > 0;
        dto.setBizType(senior ? BIZ_AR_AP_SENIOR : BIZ_AR_AP);
        dto.setBizId(String.valueOf(a.getId()));
        dto.setBizNo(a.getNo());
        dto.setTitle((AR.equals(a.getType()) ? "应收单 " : "应付单 ") + a.getNo() + " " + amount + " 元");
        Long applicantId = AccountContext.getAccountId();
        if (applicantId == null) {
            throw new BizException(FinanceErrorCode.APPROVAL_START_FAILED, "无法获取当前登录人，请重新登录后再提交审批");
        }
        dto.setApplicantId(applicantId);
        dto.setApplicantName(currentUser());
        dto.setSubjectId(String.valueOf(a.getId()));
        dto.setBizIdKind("DOC");
        java.util.Map<String, Object> form = new java.util.LinkedHashMap<>();
        form.put("arApId", String.valueOf(a.getId()));
        form.put("no", a.getNo());
        form.put("type", a.getType());
        form.put("party", a.getParty());
        form.put("amount", amount);
        form.put("contractNo", a.getContractNo());
        form.put("paymentPlanNo", a.getPaymentPlanNo());
        form.put("subject", a.getSubject());
        form.put("summary", a.getSummary());
        form.put("invoiceNo", a.getInvoiceNo());
        form.put("invoiceType", a.getInvoiceType());
        form.put("creditDays", a.getCreditDays());
        form.put("dueDate", a.getDueDate());
        form.put("date", a.getDate());
        form.put("dept", a.getDept());
        form.put("fileIds", splitFileIds(a.getFileIds()));
        dto.setFormData(form);
        dto.setCallbackUrl(internalBaseUrl + "/internal/finance/approval-callback");
        return dto;
    }

    /** 审批中心终审回调：仅 PENDING 更新，重复投递返回 false；撤回 result=3 回草稿 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean handleApprovalResult(String bizId, Boolean approved, Integer result) {
        Long id;
        try {
            id = Long.valueOf(bizId);
        } catch (NumberFormatException e) {
            log.warn("应收应付审批回调 bizId 非数字：{}", bizId);
            return false;
        }
        FinArAp a = arApMapper.selectById(id);
        if (a == null || !PENDING.equals(a.getStatus())) {
            log.info("应收应付审批回调忽略：id={} status={}", id, a == null ? "deleted" : a.getStatus());
            return false;
        }
        boolean pass = Boolean.TRUE.equals(approved) || Integer.valueOf(1).equals(result);
        String target = pass ? APPROVED : (Integer.valueOf(3).equals(result) ? DRAFT : REJECTED);
        arApMapper.update(null, new LambdaUpdateWrapper<FinArAp>()
                .eq(FinArAp::getId, id).eq(FinArAp::getStatus, PENDING)
                .set(FinArAp::getStatus, target));
        return true;
    }

    /** 审批信息反查：双 bizType 取雪花 ID 最大实例，未发起返回 null */
    @Override
    public FinanceVOs.ApprovalInfoVO approvalInfo(Long id) {
        FinArAp a = require(id);
        dataScopeService.assertCanAccessOrg(a.getOrgCode());
        ApprovalInstanceResponse found = null;
        for (String bizType : new String[]{BIZ_AR_AP, BIZ_AR_AP_SENIOR}) {
            var resp = approvalApi.latest(bizType, String.valueOf(id));
            ApprovalInstanceResponse inst = resp != null && resp.ok() ? resp.getData() : null;
            if (inst != null && inst.getId() != null
                    && (found == null || inst.getId() > found.getId())) {
                found = inst;
            }
        }
        if (found == null) {
            return null;
        }
        FinanceVOs.ApprovalInfoVO vo = new FinanceVOs.ApprovalInfoVO();
        vo.setId(String.valueOf(found.getId()));
        vo.setBizType(found.getBizType());
        vo.setBizNo(found.getBizNo());
        vo.setTitle(found.getTitle());
        vo.setStatus(found.getStatus());
        vo.setStatusName(found.getStatusName());
        vo.setApplicantName(found.getApplicantName());
        vo.setCreatedAt(found.getCreatedAt());
        vo.setFinishedAt(found.getFinishedAt());
        return vo;
    }

    /** 是否存在在途审批实例；任一在途即返回 true，审批中心不可用时 fail-closed */
    private boolean hasRunningApproval(String subjectId) {
        return approvalLauncher.hasRunning(subjectId, BIZ_AR_AP)
                || approvalLauncher.hasRunning(subjectId, BIZ_AR_AP_SENIOR);
    }

    /** 下拉候选：合同域已审批待付的付款申请，按已建应付金额算剩余额度，剩余>0 才可选 */
    @Override
    public List<PaymentPlanOptionResponse> payableOptions(String contractNo) {
        if (!StringUtils.hasText(contractNo)) {
            return List.of();
        }
        try {
            com.laimengchao.sso.contract.client.dto.R<List<PaymentPlanOptionResponse>> resp =
                    contractApi.payableOptions(contractNo.trim(), AccountContext.getAccountId());
            if (resp == null || !resp.ok() || resp.getData() == null) {
                return List.of();
            }
            List<PaymentPlanOptionResponse> out = new ArrayList<>();
            for (PaymentPlanOptionResponse p : resp.getData()) {
                if (p == null || !StringUtils.hasText(p.getNo())) {
                    continue;
                }
                BigDecimal created = paymentPlanCreatedAmount(p.getNo());
                BigDecimal total = p.getAmount() == null ? BigDecimal.ZERO : p.getAmount();
                BigDecimal remain = total.subtract(created).max(BigDecimal.ZERO);
                p.setCreatedAmount(created);
                p.setRemainAmount(remain);
                if (remain.compareTo(BigDecimal.ZERO) > 0) {
                    out.add(p);
                }
            }
            return out;
        } catch (Exception e) {
            log.warn("读取合同付款申请候选失败：{}", e.getMessage());
            return List.of();
        }
    }

    /** 下拉候选：合同域已审批待收的收款计划，按已建应收金额算剩余额度，剩余>0 才可选 */
    @Override
    public List<PaymentPlanOptionResponse> receivableOptions(String contractNo) {
        if (!StringUtils.hasText(contractNo)) {
            return List.of();
        }
        try {
            com.laimengchao.sso.contract.client.dto.R<List<PaymentPlanOptionResponse>> resp =
                    contractApi.receivableOptions(contractNo.trim(), AccountContext.getAccountId());
            if (resp == null || !resp.ok() || resp.getData() == null) {
                return List.of();
            }
            List<PaymentPlanOptionResponse> out = new ArrayList<>();
            for (PaymentPlanOptionResponse p : resp.getData()) {
                if (p == null || !StringUtils.hasText(p.getNo())) {
                    continue;
                }
                BigDecimal created = paymentPlanCreatedAmount(p.getNo());
                BigDecimal total = p.getAmount() == null ? BigDecimal.ZERO : p.getAmount();
                BigDecimal remain = total.subtract(created).max(BigDecimal.ZERO);
                p.setCreatedAmount(created);
                p.setRemainAmount(remain);
                if (remain.compareTo(BigDecimal.ZERO) > 0) {
                    out.add(p);
                }
            }
            return out;
        } catch (Exception e) {
            log.warn("读取合同收款计划候选失败：{}", e.getMessage());
            return List.of();
        }
    }

    /** 该付款申请已建应付单金额合计（逻辑删除记录不计入） */
    @Override
    public BigDecimal paymentPlanCreatedAmount(String paymentPlanNo) {
        return paymentPlanCreatedAmount(paymentPlanNo, null);
    }

    private BigDecimal paymentPlanCreatedAmount(String paymentPlanNo, Long excludeId) {
        if (!StringUtils.hasText(paymentPlanNo)) {
            return BigDecimal.ZERO;
        }
        java.util.List<FinArAp> rows = arApMapper.selectList(new LambdaQueryWrapper<FinArAp>()
                .eq(FinArAp::getPaymentPlanNo, paymentPlanNo.trim())
                .ne(excludeId != null, FinArAp::getId, excludeId));
        return rows.stream().map(FinArAp::getAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id) {
        FinArAp a = require(id);
        dataScopeService.assertCanAccessOrg(a.getOrgCode());
        if (!PENDING.equals(a.getStatus())) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "仅待审批的应收应付单可审批");
        }
        // 走审批中心的单据只能由终审回调推进，禁止手工确认绕过
        if (hasRunningApproval(String.valueOf(id))) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "该单据已发起审批中心流程，请在审批中心办理");
        }
        arApMapper.update(null, new LambdaUpdateWrapper<FinArAp>()
                .eq(FinArAp::getId, id).eq(FinArAp::getStatus, PENDING)
                .set(FinArAp::getStatus, APPROVED));
    }

    @Transactional(rollbackFor = Exception.class)
    public void post(Long id) {
        FinArAp a = require(id);
        dataScopeService.assertCanAccessOrg(a.getOrgCode());
        if (!APPROVED.equals(a.getStatus())) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "仅已通过的应收应付单可过账");
        }
        postInternal(a);
    }

    private void postInternal(FinArAp a) {
        var voucher = voucherService.createAndPost(a.getType(), a.getNo(), a.getSummary(), a.getSubject(),
                a.getAmount(), a.getDate(), a.getCreator(), a.getDept(), a.getContractNo(), a.getOrgCode());
        arApMapper.update(null, new LambdaUpdateWrapper<FinArAp>()
                .eq(FinArAp::getId, a.getId())
                .set(FinArAp::getVoucherNo, voucher.getNo())
                .set(FinArAp::getStatus, POSTED));
        afterCommit(() -> writeBackPaymentPlan(a.getId()));
    }

    /**
     * 核销：只结清当前单据本身，按核销金额累加已核销额，全额核销后状态置 PAID。
     * 不冲抵同单位其它单据（FIFO/MANUAL 目标单冲抵会误伤无关单据，2026-11-28 已废弃）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void writeOff(Long id, FinanceRequests.WriteOffRequest req) {
        FinArAp source = require(id);
        dataScopeService.assertCanAccessOrg(source.getOrgCode());
        if (req == null || req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(FinanceErrorCode.WRITEOFF_AMOUNT_INVALID);
        }
        if (!APPROVED.equals(source.getStatus()) && !POSTED.equals(source.getStatus())) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "仅已通过或已入账的单据可核销");
        }
        BigDecimal left = balanceOf(source);
        if (req.getAmount().compareTo(left) > 0) {
            throw new BizException(FinanceErrorCode.WRITEOFF_AMOUNT_INVALID);
        }
        source.setWrittenOffAmount(nvl(source.getWrittenOffAmount()).add(req.getAmount()));
        if (source.getWrittenOffAmount().compareTo(nvl(source.getAmount())) >= 0) {
            source.setStatus(PAID);
        }
        arApMapper.updateById(source);
        afterCommit(() -> {
            writeBackPaymentPlan(id);
            notifyArSettled(id);
        });
    }

    /**
     * 销售应收全部结清后回调合同域推进完成态。合同侧 tryCompleteOnArSettled 不校验应收核销状态，
     * 故「全部结清」由财务侧判定：该合同下不存在未结清（非 PAID / REJECTED）的应收单才投递。
     * 失败只记日志，不回滚核销；下次核销会重新判定。
     */
    private void notifyArSettled(Long arApId) {
        FinArAp a = arApMapper.selectById(arApId);
        if (a == null || !AR.equals(a.getType()) || !StringUtils.hasText(a.getContractNo())) {
            return;
        }
        String contractNo = a.getContractNo().trim();
        Long openCount = arApMapper.selectCount(new LambdaQueryWrapper<FinArAp>()
                .eq(FinArAp::getContractNo, contractNo)
                .eq(FinArAp::getType, AR)
                .notIn(FinArAp::getStatus, PAID, REJECTED));
        if (openCount != null && openCount > 0) {
            return;
        }
        try {
            var resp = contractApi.arSettled(contractNo);
            if (resp == null || !resp.ok()) {
                log.warn("回调合同域应收核销完成 {} 未成功：{}", contractNo,
                        resp == null ? "无响应" : resp.getMessage());
            }
        } catch (Exception e) {
            log.warn("回调合同域应收核销完成 {} 失败：{}", contractNo, e.getMessage());
        }
    }

    /** 跨服核销入口：按单号定位后复用同一套核销规则 */
    @Transactional(rollbackFor = Exception.class)
    public void writeOffByNo(String no, FinanceRequests.WriteOffRequest req) {
        if (!StringUtils.hasText(no)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "核销单号不能为空");
        }
        FinArAp a = arApMapper.selectOne(new LambdaQueryWrapper<FinArAp>()
                .eq(FinArAp::getNo, no.trim())
                .last("limit 1"));
        if (a == null) {
            throw new BizException(FinanceErrorCode.AR_AP_NOT_FOUND);
        }
        writeOff(a.getId(), req);
    }

    /**
     * 销售合同验收推应收：先读合同域验收单（读失败按默认值兜底），
     * 验收不合格直接拒绝；请求参数优先，缺失部分用验收单补齐。
     */
    @Transactional(rollbackFor = Exception.class)
    public FinanceVOs.ArApVO createFromAcceptance(FinanceRequests.AcceptanceArRequest req) {
        if (req == null || !StringUtils.hasText(req.getAcceptanceNo())) {
            throw new BizException(FinanceErrorCode.ACCEPTANCE_INVALID);
        }
        AcceptanceResponse acceptance = null;
        try {
            var resp = acceptanceApi.getByNo(req.getAcceptanceNo().trim());
            acceptance = resp == null || !resp.ok() ? null : resp.getData();
        } catch (Exception e) {
            log.warn("查询合同验收单失败，按入参生成应收：no={}，原因={}", req.getAcceptanceNo(), e.getMessage());
        }
        if (acceptance != null && acceptance.getResult() != null && acceptance.getResult().contains("不合格")
                && !acceptance.getResult().contains("部分合格")) {
            throw new BizException(FinanceErrorCode.ACCEPTANCE_INVALID, "验收不合格，不能生成应收");
        }
        String contractNo = StringUtils.hasText(req.getContractNo())
                ? req.getContractNo() : (acceptance == null ? null : acceptance.getContractNo());
        BigDecimal amount = req.getAmount();
        if (!StringUtils.hasText(contractNo) || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(FinanceErrorCode.ACCEPTANCE_INVALID, "缺少合同号或应收金额");
        }
        String summary = StringUtils.hasText(req.getSummary())
                ? req.getSummary() : (contractNo + " 验收款");
        String party = StringUtils.hasText(req.getParty()) ? req.getParty() : contractNo;
        LocalDate date = req.getDate() == null ? LocalDate.now() : req.getDate();
        FinArAp a = build(AR, party, amount, contractNo, "主营业务收入", summary, date,
                req.getDept(), req.getOrgCode());
        a.setStatus(PENDING);
        arApMapper.insert(a);
        return toVO(a);
    }

    /** 应收账龄：分档来自埋点 finance.aging.buckets，按当前筛选条件全量聚合；已结清/未来日期不计入 */
    public List<FinanceVOs.AgingBucketVO> aging(String type, String status, String keyword, String contractNo,
                                                 LocalDate from, LocalDate to) {
        LambdaQueryWrapper<FinArAp> w = query(type, status, keyword, contractNo, from, to);
        w.eq(FinArAp::getType, AR)
                .in(FinArAp::getStatus, APPROVED, POSTED)
                .select(FinArAp::getDate, FinArAp::getAmount, FinArAp::getWrittenOffAmount);
        List<FinArAp> rows = arApMapper.selectList(w);
        List<Integer> configured = embedPointService.agingBuckets();
        if (configured == null || configured.isEmpty()) {
            configured = List.of(30, 60, 90, 180, 365);
        }
        List<FinanceVOs.AgingBucketVO> out = new ArrayList<>();
        int min = 0;
        int lastMax = 0;
        for (int max : configured) {
            final int lo = min;
            final int hi = max;
            BigDecimal value = BigDecimal.ZERO;
            for (FinArAp a : rows) {
                Long age = ageOf(a);
                if (age != null && age >= lo && age <= hi) {
                    value = value.add(balanceOf(a));
                }
            }
            FinanceVOs.AgingBucketVO vo = new FinanceVOs.AgingBucketVO();
            vo.setLabel(lo + "–" + hi + " 天");
            vo.setMinDays(lo);
            vo.setMaxDays(hi);
            vo.setValue(value);
            out.add(vo);
            min = max + 1;
            lastMax = max;
        }
        // 配置末档通常是 365 天，超过部分不能丢弃；统一补一个开放式「1 年以上」档
        if (lastMax < Integer.MAX_VALUE) {
            final int lo = lastMax + 1;
            BigDecimal value = BigDecimal.ZERO;
            for (FinArAp a : rows) {
                Long age = ageOf(a);
                if (age != null && age >= lo) {
                    value = value.add(balanceOf(a));
                }
            }
            FinanceVOs.AgingBucketVO vo = new FinanceVOs.AgingBucketVO();
            vo.setLabel(lastMax == 365 ? "1 年以上" : lo + " 天以上");
            vo.setMinDays(lo);
            vo.setMaxDays(Integer.MAX_VALUE);
            vo.setValue(value);
            out.add(vo);
        }
        BigDecimal total = out.stream().map(FinanceVOs.AgingBucketVO::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        for (FinanceVOs.AgingBucketVO vo : out) {
            vo.setPercent(total.compareTo(BigDecimal.ZERO) == 0 ? 0
                    : vo.getValue().multiply(BigDecimal.valueOf(100))
                    .divide(total, 0, java.math.RoundingMode.HALF_UP).intValue());
        }
        return out;
    }

    /** 合同域按合同号查应付单（系统间调用，不经用户数据范围） */
    public List<FinanceVOs.ArApVO> payablesByContract(String contractNo) {
        if (!StringUtils.hasText(contractNo)) {
            return List.of();
        }
        List<FinArAp> rows = arApMapper.selectList(new LambdaQueryWrapper<FinArAp>()
                .eq(FinArAp::getType, AP)
                .eq(FinArAp::getContractNo, (contractNo == null ? null : contractNo.trim()))
                .orderByDesc(FinArAp::getDate));
        List<FinanceVOs.ArApVO> out = new ArrayList<>();
        for (FinArAp a : rows) {
            out.add(toVO(a));
        }
        return out;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        FinArAp a = require(id);
        dataScopeService.assertCanAccessOrg(a.getOrgCode());
        if (!canDelete(a)) {
            throw new BizException(FinanceErrorCode.STATUS_INVALID, "仅草稿或已驳回的应收应付单可由制单人删除");
        }
        arApMapper.deleteById(id);
        // 单据删除时随单移除待办，消息中心不再展示
        todoSupport.deleted(FinanceTodoSupport.BIZ_AR_AP, id);
    }

    /**
     * 是否允许当前登录人删除：状态 ∈ {草稿 DRAFT, 已驳回 REJECTED} 且是制单人。
     * 驳回态一定发起过审批，按审批实例 applicant_id（账号 ID）精确判定；
     * 草稿态未发起审批，沿用数据范围内可删的既有能力。
     */
    private boolean canDelete(FinArAp a) {
        String st = a.getStatus();
        if (!DRAFT.equals(st) && !REJECTED.equals(st)) {
            return false;
        }
        if (!REJECTED.equals(st)) {
            return true;
        }
        Long current = AccountContext.getAccountId();
        if (current == null) {
            return false;
        }
        com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse found = null;
        for (String bizType : new String[]{BIZ_AR_AP, BIZ_AR_AP_SENIOR}) {
            var resp = approvalApi.latest(bizType, String.valueOf(a.getId()));
            var inst = resp != null && resp.ok() ? resp.getData() : null;
            if (inst != null && inst.getId() != null
                    && (found == null || inst.getId() > found.getId())) {
                found = inst;
            }
        }
        return found != null && current.equals(found.getApplicantId());
    }

    /** 前端 file_id 列表去重去空，落库为逗号分隔串 */
    private static String normalizeFileIds(java.util.List<String> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return "";
        }
        return fileIds.stream().filter(StringUtils::hasText).map(String::trim)
                .distinct().collect(java.util.stream.Collectors.joining(","));
    }

    /** 逗号分隔 file_ids 还原为列表 */
    private static java.util.List<String> splitFileIds(String raw) {
        return StringUtils.hasText(raw)
                ? java.util.Arrays.stream(raw.split(",")).map(String::trim)
                        .filter(s -> !s.isEmpty()).distinct().toList()
                : java.util.List.of();
    }

    private void validate(FinanceRequests.ArApSaveRequest req) {
        if (req == null || !StringUtils.hasText(req.getParty()) || !StringUtils.hasText(req.getType())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "往来单位与类型不能为空");
        }
        if (!AR.equals(req.getType()) && !AP.equals(req.getType())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "类型只能是 AR 或 AP");
        }
        if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "金额必须大于零");
        }
    }

    /** 手工建单必填校验（2026-11-28 用户定稿）：除摘要外全部必填，防止绕过前端 */
    private void validateStrict(FinanceRequests.ArApSaveRequest req) {
        validateStrict(req, null);
    }

    /** excludeId 用于编辑时排除自身已占用的计划额度 */
    private void validateStrict(FinanceRequests.ArApSaveRequest req, Long excludeId) {
        if (!StringUtils.hasText(req.getContractNo())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择关联合同");
        }
        if (!StringUtils.hasText(req.getSubject())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择会计科目");
        }
        if (!StringUtils.hasText(req.getInvoiceNo())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请填写发票号");
        }
        if (!StringUtils.hasText(req.getInvoiceType())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择发票类型");
        }
        if (req.getCreditDays() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择账期天数");
        }
        if (req.getDueDate() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择到期日");
        }
        if (req.getDate() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择发生日期");
        }
        if (!StringUtils.hasText(req.getDept())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择归属部门");
        }
        if (AP.equals(req.getType())) {
            if (!StringUtils.hasText(req.getPaymentPlanNo())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请选择付款申请");
            }
            validatePaymentPlan(req, excludeId);
        } else if (AR.equals(req.getType())) {
            if (!StringUtils.hasText(req.getPaymentPlanNo())) {
                throw new BizException(ErrorCode.PARAM_ERROR, "请选择收款计划");
            }
            validateReceivablePlan(req, excludeId);
        }
    }

    /** AR 按单笔收款计划建单：校验同合同、审批状态、金额上限（计划金额 − 已建金额） */
    private void validateReceivablePlan(FinanceRequests.ArApSaveRequest req) {
        validateReceivablePlan(req, null);
    }

    private void validateReceivablePlan(FinanceRequests.ArApSaveRequest req, Long excludeId) {
        String planNo = req.getPaymentPlanNo().trim();
        try {
            var resp = contractApi.receivableOptions(req.getContractNo().trim(), AccountContext.getAccountId());
            if (resp == null || !resp.ok() || resp.getData() == null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "无法校验收款计划，请稍后重试");
            }
            PaymentPlanOptionResponse plan = resp.getData().stream()
                    .filter(p -> p != null && planNo.equals(p.getNo()))
                    .findFirst().orElse(null);
            if (plan == null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "收款计划不存在、状态不是已审批待收，或不属于该合同");
            }
            BigDecimal created = paymentPlanCreatedAmount(planNo, excludeId);
            BigDecimal total = plan.getAmount() == null ? BigDecimal.ZERO : plan.getAmount();
            BigDecimal remain = total.subtract(created).max(BigDecimal.ZERO);
            if (remain.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "该收款计划已建满应收单，请勿重复建单");
            }
            if (req.getAmount() != null && req.getAmount().compareTo(remain) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "本次实收不能超过收款计划 " + planNo + " 的剩余可建金额 " + remain);
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "校验收款计划失败，请稍后重试");
        }
    }

    /** AP 按单笔付款申请建单：校验同合同、审批状态、金额上限（申请金额 - 已建金额） */
    private void validatePaymentPlan(FinanceRequests.ArApSaveRequest req) {
        validatePaymentPlan(req, null);
    }

    private void validatePaymentPlan(FinanceRequests.ArApSaveRequest req, Long excludeId) {
        String planNo = req.getPaymentPlanNo().trim();
        try {
            var resp = contractApi.payableOptions(req.getContractNo().trim(), AccountContext.getAccountId());
            if (resp == null || !resp.ok() || resp.getData() == null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "无法校验付款申请，请稍后重试");
            }
            PaymentPlanOptionResponse plan = resp.getData().stream()
                    .filter(p -> p != null && planNo.equals(p.getNo()))
                    .findFirst().orElse(null);
            if (plan == null) {
                throw new BizException(ErrorCode.PARAM_ERROR, "付款申请不存在、状态不是已审批待付，或不属于该合同");
            }
            BigDecimal created = paymentPlanCreatedAmount(planNo, excludeId);
            BigDecimal total = plan.getAmount() == null ? BigDecimal.ZERO : plan.getAmount();
            BigDecimal remain = total.subtract(created).max(BigDecimal.ZERO);
            if (remain.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "该付款申请已建满应付单，请勿重复建单");
            }
            if (req.getAmount() != null && req.getAmount().compareTo(remain) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR,
                        "本次实付不能超过付款申请 " + planNo + " 的剩余可建金额 " + remain);
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "校验付款申请失败，请稍后重试");
        }
    }

    private FinArAp build(String type, String party, BigDecimal amount, String contractNo,
                          String subject, String summary, LocalDate date, String dept, String orgCode) {
        FinArAp a = new FinArAp();
        a.setNo(AP.equals(type) ? bizNoService.nextPayable() : bizNoService.next(BizNoServiceImpl.TABLE_AR_AP));
        a.setType(type);
        a.setParty(party.trim());
        a.setAmount(amount);
        a.setContractNo(StringUtils.hasText(contractNo) ? contractNo.trim() : null);
        a.setSubject(StringUtils.hasText(subject) ? subject.trim() : "");
        a.setSummary(StringUtils.hasText(summary) ? summary.trim() : "");
        a.setDate(date == null ? LocalDate.now() : date);
        a.setDept(StringUtils.hasText(dept) ? dept.trim() : "");
        a.setCreator(currentUser());
        a.setWrittenOffAmount(BigDecimal.ZERO);
        a.setOrgCode(dataScopeService.orgCodeOf(orgCode));
        return a;
    }

    private FinArAp require(Long id) {
        FinArAp a = id == null ? null : arApMapper.selectById(id);
        if (a == null) {
            throw new BizException(FinanceErrorCode.AR_AP_NOT_FOUND);
        }
        return a;
    }

    private BigDecimal balanceOf(FinArAp a) {
        BigDecimal total = nvl(a.getAmount());
        BigDecimal done = nvl(a.getWrittenOffAmount());
        return done.compareTo(total) >= 0 ? BigDecimal.ZERO : total.subtract(done);
    }

    /** 账龄天数：仅未结清、有未核销余额且单据日期不晚于今天才计算；否则返回 null 供前端显示「—」。 */
    private Long ageOf(FinArAp a) {
        if (a == null || a.getDate() == null || PAID.equals(a.getStatus())
                || balanceOf(a).compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        long age = ChronoUnit.DAYS.between(a.getDate(), LocalDate.now());
        return age < 0 ? null : age;
    }

    /**
     * 过账 / 核销成功后回写合同计划：累计入账金额取该单号下所有已入账 / 已付款单据金额之和。
     * AP 单按 FK 单号回写付款计划；AR 单按 SK 单号回写收款计划（2026-11-28 收款计划上线）。
     * 回写失败只记日志，不回滚财务过账 / 核销；合同侧保持原状态，下次操作会重新累计覆盖。
     */
    private void writeBackPaymentPlan(Long arApId) {
        FinArAp a = arApMapper.selectById(arApId);
        if (a == null || !StringUtils.hasText(a.getPaymentPlanNo())) {
            return;
        }
        BigDecimal settled = arApMapper.selectList(new LambdaQueryWrapper<FinArAp>()
                        .eq(FinArAp::getPaymentPlanNo, a.getPaymentPlanNo().trim())
                        .eq(FinArAp::getType, a.getType())
                        .in(FinArAp::getStatus, POSTED, PAID))
                .stream().map(FinArAp::getAmount).filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        try {
            contractApi.writeBackByNo(a.getPaymentPlanNo().trim(), a.getNo(), a.getVoucherNo(),
                    a.getStatus(), settled);
        } catch (Exception e) {
            log.warn("回写合同付款申请 {} 入账状态失败：{}", a.getPaymentPlanNo(), e.getMessage());
        }
    }

    /** 业务落库后再跨服务回写，避免合同域读到尚未提交的数据；无事务时立即执行。 */
    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    /** 制单人取当前登录人姓名（账号中心昵称），无登录上下文时回落 system */
    private String currentUser() {
        return currentUserSupport.displayName();
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private FinanceVOs.ArApVO toVO(FinArAp a) {
        FinanceVOs.ArApVO vo = new FinanceVOs.ArApVO();
        vo.setId(a.getId());
        vo.setNo(a.getNo());
        vo.setParty(a.getParty());
        vo.setType(a.getType());
        // 薪资类往来金额按 finance:salary:view 独立脱敏
        boolean salary = a.getSubject() != null && a.getSubject().contains("薪");
        boolean reveal = !salary || dataScopeService.canRevealSalary();
        vo.setAmount(reveal ? a.getAmount() : null);
        vo.setBalance(reveal ? balanceOf(a) : null);
        Long age = ageOf(a);
        vo.setAgeDays(age == null ? null : (int) Math.min(age, Integer.MAX_VALUE));
        vo.setContractNo(a.getContractNo());
        vo.setPaymentPlanNo(a.getPaymentPlanNo());
        vo.setVoucherNo(a.getVoucherNo());
        vo.setStatus(a.getStatus());
        vo.setDate(a.getDate());
        vo.setSubject(a.getSubject());
        vo.setSummary(a.getSummary());
        java.util.List<String> fileIds = splitFileIds(a.getFileIds());
        vo.setFileIds(fileIds);
        java.util.List<String> urls = new java.util.ArrayList<>();
        com.laimengchao.sso.file.client.dto.SignUrlRequest signReq =
                new com.laimengchao.sso.file.client.dto.SignUrlRequest();
        signReq.setPurpose("VIEW");
        signReq.setExpiresSeconds(SIGN_EXPIRE_SECONDS);
        for (String fileId : fileIds) {
            try {
                var resp = fileApi.sign(fileId, signReq);
                if (resp != null && resp.ok() && resp.getData() != null && resp.getData().getUrl() != null) {
                    urls.add(resp.getData().getUrl());
                }
            } catch (Exception ignored) {
                // 签名失败不影响应收应付单主流程
            }
        }
        vo.setAttachmentUrls(urls);
        vo.setPaymentStage(a.getPaymentStage());
        vo.setInvoiceNo(a.getInvoiceNo());
        vo.setInvoiceType(a.getInvoiceType());
        vo.setCreditDays(a.getCreditDays());
        vo.setDueDate(a.getDueDate());
        vo.setDept(a.getDept());
        vo.setOrgCode(a.getOrgCode());
        vo.setCreatedAt(a.getCreatedAt());
        vo.setCanDelete(canDelete(a));
        return vo;
    }
}
