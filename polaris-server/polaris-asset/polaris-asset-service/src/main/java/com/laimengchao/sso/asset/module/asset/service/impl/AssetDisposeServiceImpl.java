package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DisposeSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDepreciationMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDisposeMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetDisposeService;
import com.laimengchao.sso.asset.module.asset.support.AssetApprovalSupport;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.module.asset.support.AssetTodoSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 资产报废处置实现：单据侧生命周期 + 审批回调；财务闭环由 AssetDisposeFinanceService 承担。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetDisposeServiceImpl implements AssetDisposeService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    /** 可删除状态：草稿 / 编辑中 / 已驳回 */
    private static final List<String> DELETABLE_STATUS = List.of("DRAFT", "EDITING", "REJECTED");

    private final AssetDisposeMapper mapper;
    private final AssetCardMapper cardMapper;
    private final AssetDepreciationMapper depreciationMapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;
    private final AssetApprovalSupport approvalSupport;
    private final ApprovalApi approvalApi;
    private final AssetTodoSupport todoSupport;

    @Override
    public PageResult<AssetDispose> list(String keyword, String status, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status.trim();
        LambdaQueryWrapper<AssetDispose> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetDispose::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetDispose::getNo, kw)
                    .or().like(AssetDispose::getCardNo, kw)
                    .or().like(AssetDispose::getAssetName, kw)
                    .or().like(AssetDispose::getReason, kw)
                    .or().like(AssetDispose::getSourceCheckNo, kw));
        }
        if (st != null) {
            w.eq(AssetDispose::getStatus, st);
        }
        w.orderByDesc(AssetDispose::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDispose create(DisposeSaveRequest request) {
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, request.getCardNo() == null ? "" : request.getCardNo().trim())
                .last("limit 1"));
        if (card == null) {
            throw new IllegalArgumentException("资产卡片不存在：" + request.getCardNo());
        }
        if ("DISPOSED".equals(card.getStatus())) {
            throw new IllegalStateException("该资产已报废，不可重复发起报废申请");
        }
        // 同一卡片不允许存在进行中的报废单（审批中/财务处理中/财务失败），防止重复报废。
        long running = mapper.selectCount(new LambdaQueryWrapper<AssetDispose>()
                .eq(AssetDispose::getCardNo, card.getAssetNo())
                .in(AssetDispose::getStatus, List.of("APPROVING", "FINANCE_PROCESSING", "FINANCE_FAILED")));
        if (running > 0) {
            throw new IllegalStateException("该资产已有进行中的报废单，不可重复申请");
        }

        AssetDispose e = new AssetDispose();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_DISPOSE));
        e.setOrgCode(support.resolveOrg(e.getOrgCode() != null && !e.getOrgCode().isBlank()
                ? e.getOrgCode() : card.getOrgCode()));

        // 建单快照：名称/规格/原值/成本中心一律取卡片，避免卡片后续变更导致历史口径漂移。
        e.setCardNo(card.getAssetNo());
        e.setAssetName(card.getName());
        e.setSpec(card.getSpec());
        BigDecimal original = card.getOriginalValue() == null ? ZERO : card.getOriginalValue();
        e.setOriginalValue(original);
        e.setCostCenter(request.getCostCenter() != null && !request.getCostCenter().isBlank()
                ? request.getCostCenter() : "");

        // 累计折旧取该卡片全部已入账折旧明细；净值 = 原值 − 累计折旧，作为清理凭证金额落库。
        BigDecimal accumDep = sumDepreciation(card.getAssetNo());
        e.setAccumDep(accumDep);
        BigDecimal net = original.subtract(accumDep).setScale(2, RoundingMode.HALF_UP);
        if (net.compareTo(ZERO) < 0) net = ZERO;
        e.setAmount(net);
        if (e.getReason() == null || e.getReason().isBlank()) {
            throw new IllegalArgumentException("请填写报废原因");
        }
        if (e.getApplyDate() == null || e.getApplyDate().isBlank()) {
            e.setApplyDate(LocalDate.now().toString());
        }
        // 原值核销与预算释放按一期口径 = 原值。
        e.setWriteOffAmount(original);
        e.setReleasedBudget(original);

        // 闭环快照：制单人、部门、预算年度（卡片入库年度固化）、财务状态初始 NONE。
        e.setApplicantId(currentAccountId());
        e.setDept(card.getDeptName() == null ? "" : card.getDeptName());
        e.setBudgetYear(resolveBudgetYear(card));
        e.setFinanceStatus("NONE");
        e.setFinanceRetryCount(0);
        e.setFinanceError("");

        if (approvalSupport.enabled() && !"DONE".equals(e.getStatus()) && !"DISPOSED".equals(e.getStatus())) {
            // 审批模式：处置单置 APPROVING，卡片保持原状态，终审通过后才由财务 worker 置 DISPOSED。
            e.setStatus("APPROVING");
            mapper.insert(e);
            var inst = launchApproval(e, card, original, net);
            if (inst != null && inst.getId() != null) {
                e.setApprovalInstanceId(inst.getId());
                mapper.updateById(e);
            }
        } else {
            // 审批未开启时，直接落到财务处理队列（不再直接改卡片，保持闭环口径一致）。
            e.setStatus("FINANCE_PROCESSING");
            e.setFinanceStatus("PENDING");
            mapper.insert(e);
        }
        todoSupport.created(AssetTodoSupport.BIZ_DISPOSE, AssetTodoSupport.RULE_DISPOSE,
                e.getId(), e.getNo(), e.getAssetName(), "/disposes");
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDispose update(String id, DisposeSaveRequest request) {
        AssetDispose old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        // 仅草稿/编辑中/驳回可改；审批中、财务处理中、已处置不可改。
        if (!DELETABLE_STATUS.contains(old.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "当前状态不可修改报废单");
        }
        AssetDispose e = new AssetDispose();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setNo(old.getNo());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        // 快照字段与净值不可被编辑覆盖，保持建单口径。
        e.setAssetName(old.getAssetName());
        e.setSpec(old.getSpec());
        e.setOriginalValue(old.getOriginalValue());
        e.setAccumDep(old.getAccumDep());
        e.setAmount(old.getAmount());
        e.setWriteOffAmount(old.getWriteOffAmount());
        e.setReleasedBudget(old.getReleasedBudget());
        e.setApplicantId(old.getApplicantId());
        e.setDept(old.getDept());
        e.setBudgetYear(old.getBudgetYear());
        e.setFinanceStatus(old.getFinanceStatus());
        e.setStatus("EDITING");
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        AssetDispose e = support.require(mapper, id);
        if (!canDelete(e)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅草稿、编辑中或已驳回状态可由制单人删除");
        }
        support.softDelete(mapper, id, AssetDispose::getOrgCode);
        todoSupport.deleted(AssetTodoSupport.BIZ_DISPOSE, e.getId());
    }

    @Override
    public boolean canDelete(AssetDispose e) {
        if (e == null || !DELETABLE_STATUS.contains(e.getStatus())) return false;
        Long current = AccountContext.getAccountId();
        if (current == null) return false;
        // 建单已写 applicantId：精确按制单人判定。
        if (e.getApplicantId() != null && e.getApplicantId() > 0) {
            return current.equals(e.getApplicantId());
        }
        // 历史单 applicantId 缺失：按审批实例申请人兜底（驳回态一定发起过审批）。
        ApprovalInstanceResponse inst = approvalSupport.latest(String.valueOf(e.getId()),
                AssetApprovalSupport.BIZ_DISPOSE);
        return inst != null && current.equals(inst.getApplicantId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDispose resubmit(String id, DisposeSaveRequest request) {
        AssetDispose old = support.require(mapper, id);
        if (!"REJECTED".equals(old.getStatus()) && !"EDITING".equals(old.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅已驳回或编辑中的报废单可修改重提");
        }
        if (!canDelete(old)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅制单人可修改重提报废单");
        }
        // 沿用 update 的可变字段口径，但重提直接置 APPROVING 并重新发起审批。
        update(id, request);
        AssetDispose e = mapper.selectById(old.getId());
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, e.getCardNo() == null ? "" : e.getCardNo()).last("limit 1"));
        e.setStatus("APPROVING");
        e.setFinanceStatus("NONE");
        e.setFinanceError("");
        mapper.updateById(e);
        if (card != null && approvalSupport.enabled()) {
            var inst = launchApproval(e, card, e.getOriginalValue(), e.getAmount());
            if (inst != null && inst.getId() != null) {
                e.setApprovalInstanceId(inst.getId());
                mapper.updateById(e);
            }
        } else {
            e.setStatus("FINANCE_PROCESSING");
            e.setFinanceStatus("PENDING");
            mapper.updateById(e);
        }
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDispose retryFinance(String id) {
        AssetDispose e = support.require(mapper, id);
        if (!"FINANCE_FAILED".equals(e.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅财务处理失败的单据可重试");
        }
        e.setStatus("FINANCE_PROCESSING");
        e.setFinanceStatus("PENDING");
        e.setFinanceError("");
        e.setFinanceRetryCount(0);
        mapper.updateById(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleApprovalResult(String bizId, boolean pass, Integer result) {
        if (bizId == null || bizId.isBlank()) return;
        AssetDispose e;
        try {
            e = mapper.selectById(Long.valueOf(bizId));
        } catch (NumberFormatException ignored) {
            return;
        }
        // 幂等：只处理审批中的处置单；重复回调直接返回。
        if (e == null || !"APPROVING".equals(e.getStatus())) return;
        if (!pass) {
            e.setStatus("REJECTED");
            e.setFinanceStatus("NONE");
            mapper.updateById(e);
            return;
        }
        // 审批通过不直接置终态、不改卡片：进入财务处理中，由 worker 完成闭环后才置 DISPOSED。
        e.setStatus("FINANCE_PROCESSING");
        e.setFinanceStatus("PENDING");
        e.setFinanceError("");
        e.setFinanceRetryCount(0);
        mapper.updateById(e);
    }

    /** 启动审批（create/resubmit 复用），返回审批实例用于详情跳转 */
    private ApprovalInstanceResponse launchApproval(AssetDispose e, AssetCard card, BigDecimal original, BigDecimal net) {
        var dto = approvalSupport.baseDTO(AssetApprovalSupport.BIZ_DISPOSE, String.valueOf(e.getId()),
                e.getNo(), "资产报废审批 · " + card.getName(), card.getDeptName());
        dto.getFormData().put("disposeId", String.valueOf(e.getId()));
        dto.getFormData().put("no", e.getNo());
        dto.getFormData().put("assetNo", e.getCardNo());
        dto.getFormData().put("assetName", e.getAssetName());
        dto.getFormData().put("spec", e.getSpec() == null ? "" : e.getSpec());
        dto.getFormData().put("originalValue", original.toPlainString());
        dto.getFormData().put("netValue", net.toPlainString());
        dto.getFormData().put("reason", e.getReason());
        dto.getFormData().put("applyDate", e.getApplyDate());
        dto.getFormData().put("method", e.getMethod() == null ? "" : e.getMethod());
        dto.getFormData().put("dept", card.getDeptName() == null ? "" : card.getDeptName());
        return approvalSupport.launch(() -> dto);
    }

    /** 财务闭环成功后由 FinanceService 回调：卡片置已报废（仅此处改卡片状态）。 */
    @Transactional(rollbackFor = Exception.class)
    public void markDisposed(AssetDispose e) {
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, e.getCardNo() == null ? "" : e.getCardNo().trim())
                .last("limit 1"));
        if (card == null) return;
        card.setStatus("DISPOSED");
        card.setVoucherNo(e.getVoucherNo());
        cardMapper.updateById(card);
    }

    private Long currentAccountId() {
        Long id = AccountContext.getAccountId();
        return id == null ? 0L : id;
    }

    /** 预算年度：卡片入库年度（created_at 年份）固化，无日期退化到申请年度。 */
    private Integer resolveBudgetYear(AssetCard card) {
        if (card.getCreatedAt() != null) return card.getCreatedAt().getYear();
        return LocalDate.now().getYear();
    }

    private BigDecimal sumDepreciation(String cardNo) {
        List<AssetDepreciation> rows = depreciationMapper.selectList(new LambdaQueryWrapper<AssetDepreciation>()
                .eq(AssetDepreciation::getCardNo, cardNo == null ? "" : cardNo));
        BigDecimal sum = ZERO;
        for (AssetDepreciation d : rows) {
            if (d.getAmount() != null) sum = sum.add(d.getAmount());
        }
        return sum.setScale(2, RoundingMode.HALF_UP);
    }
}
