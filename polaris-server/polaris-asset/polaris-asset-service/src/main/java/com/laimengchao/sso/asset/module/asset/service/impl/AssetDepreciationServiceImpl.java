package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.DepreciationSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetDepreciation;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDepreciationMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetDepreciationService;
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
import java.util.List;

/** 资产折旧明细实现：单据生命周期 + 审批回调；凭证闭环由 AssetDepreciationFinanceService 承担。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetDepreciationServiceImpl implements AssetDepreciationService {

    private static final BigDecimal DEFAULT_RESIDUAL_RATE = new BigDecimal("5");
    private static final int DEFAULT_DEP_MONTHS = 60;
    private static final String DEFAULT_SUBJECT = "固定资产";
    private static final List<String> DELETABLE_STATUS = List.of("DRAFT", "EDITING", "REJECTED");

    private final AssetDepreciationMapper mapper;
    private final AssetCardMapper cardMapper;
    private final DataScopeService dataScopeService;
    private final AssetExtensionSupport support;
    private final AssetApprovalSupport approvalSupport;
    private final ApprovalApi approvalApi;
    private final AssetTodoSupport todoSupport;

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

        AssetDepreciation e = buildEntity(request, card, null);
        e.setApplicantId(currentAccountId());
        e.setFinanceStatus("NONE");
        e.setFinanceRetryCount(0);
        e.setFinanceError("");
        if (approvalSupport.enabled()) {
            e.setStatus("APPROVING");
            mapper.insert(e);
            launchApproval(e, card);
        } else {
            e.setStatus("FINANCE_PROCESSING");
            e.setFinanceStatus("PENDING");
            mapper.insert(e);
        }
        todoSupport.created(AssetTodoSupport.BIZ_DEPRECIATION, AssetTodoSupport.RULE_DEPRECIATION,
                e.getId(), depreciationNo(e),
                (e.getAssetName() == null || e.getAssetName().isBlank() ? e.getCardNo() : e.getAssetName()) + " · " + e.getPeriod(),
                "/depreciations");
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDepreciation update(String id, DepreciationSaveRequest request) {
        AssetDepreciation old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        if (!DELETABLE_STATUS.contains(old.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "当前状态不可修改折旧单");
        }
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, old.getCardNo()));
        AssetDepreciation e = buildEntity(request, card, old);
        e.setId(old.getId());
        e.setCardNo(old.getCardNo());
        e.setApplicantId(old.getApplicantId());
        e.setApprovalInstanceId(old.getApprovalInstanceId());
        e.setFinanceStatus(old.getFinanceStatus());
        e.setFinanceError(old.getFinanceError());
        e.setFinanceRetryCount(old.getFinanceRetryCount());
        e.setVoucherNo(old.getVoucherNo());
        e.setStatus("EDITING");
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        AssetDepreciation e = support.require(mapper, id);
        if (!canDelete(e)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅草稿、编辑中或已驳回状态可由制单人删除");
        }
        support.softDelete(mapper, id, AssetDepreciation::getOrgCode);
        todoSupport.deleted(AssetTodoSupport.BIZ_DEPRECIATION, e.getId());
    }

    @Override
    public boolean canDelete(AssetDepreciation e) {
        if (e == null || !DELETABLE_STATUS.contains(e.getStatus())) return false;
        Long current = AccountContext.getAccountId();
        if (current == null) return false;
        Long applicant = e.getApplicantId();
        if (applicant != null && applicant > 0) return applicant.equals(current);
        ApprovalInstanceResponse inst = approvalSupport.latest(String.valueOf(e.getId()), AssetApprovalSupport.BIZ_DEPRECIATION);
        return inst != null && current.equals(inst.getApplicantId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDepreciation resubmit(String id, DepreciationSaveRequest request) {
        AssetDepreciation old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        if (!"REJECTED".equals(old.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅已驳回状态可修改重提");
        }
        if (!canDelete(old)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅制单人可修改重提");
        }
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, old.getCardNo()));
        AssetDepreciation e = buildEntity(request, card, old);
        e.setId(old.getId());
        e.setCardNo(old.getCardNo());
        e.setApplicantId(old.getApplicantId());
        e.setVoucherNo("");
        e.setFinanceStatus("NONE");
        e.setFinanceError("");
        e.setFinanceRetryCount(0);
        e.setStatus("APPROVING");
        mapper.updateById(e);
        launchApproval(e, card);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDepreciation retryFinance(String id) {
        AssetDepreciation e = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(e.getOrgCode());
        if (!"FINANCE_FAILED".equals(e.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅财务处理失败状态可重试");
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
        AssetDepreciation e = support.require(mapper, bizId);
        if (!"APPROVING".equals(e.getStatus())) return;
        if (!pass) {
            e.setStatus("REJECTED");
            e.setFinanceStatus("NONE");
            mapper.updateById(e);
            return;
        }
        e.setStatus("FINANCE_PROCESSING");
        e.setFinanceStatus("PENDING");
        e.setFinanceError("");
        e.setFinanceRetryCount(0);
        mapper.updateById(e);
    }

    /** 构建实体：新建取卡片快照，编辑取旧值兜底 */
    private AssetDepreciation buildEntity(DepreciationSaveRequest request, AssetCard card, AssetDepreciation old) {
        AssetDepreciation e = new AssetDepreciation();
        BeanUtils.copyProperties(request, e);
        e.setCardNo(old != null ? old.getCardNo() : (card == null ? null : card.getAssetNo()));
        e.setAssetName(valueOr(request.getAssetName(), card != null ? card.getName() : (old == null ? null : old.getAssetName())));
        e.setSpec(valueOr(request.getSpec(), card != null ? card.getSpec() : (old == null ? null : old.getSpec())));
        e.setOriginalValue(request.getOriginalValue() != null ? request.getOriginalValue()
                : (card != null ? card.getOriginalValue() : (old == null ? null : old.getOriginalValue())));
        BigDecimal rate = request.getResidualRate() != null ? request.getResidualRate()
                : (old != null && old.getResidualRate() != null ? old.getResidualRate() : DEFAULT_RESIDUAL_RATE);
        Integer months = request.getDepMonths() != null && request.getDepMonths() > 0 ? request.getDepMonths()
                : (old != null && old.getDepMonths() != null && old.getDepMonths() > 0 ? old.getDepMonths() : DEFAULT_DEP_MONTHS);
        e.setResidualRate(rate);
        e.setDepMonths(months);
        e.setSubject(valueOr(request.getSubject(), old != null ? old.getSubject() : DEFAULT_SUBJECT));
        e.setCostCenter(valueOr(request.getCostCenter(), card != null ? card.getDeptName() : (old == null ? null : old.getCostCenter())));
        BigDecimal original = e.getOriginalValue() == null ? BigDecimal.ZERO : e.getOriginalValue();
        BigDecimal amount = request.getAmount() != null ? request.getAmount()
                : original.multiply(BigDecimal.ONE.subtract(rate.divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)))
                        .divide(new BigDecimal(months), 2, RoundingMode.HALF_UP);
        e.setAmount(amount);
        e.setOrgCode(valueOr(request.getOrgCode(), old != null ? old.getOrgCode() : (card == null ? null : card.getOrgCode())));
        if (e.getOrgCode() == null || e.getOrgCode().isBlank()) {
            e.setOrgCode(support.resolveOrg(null));
        }
        return e;
    }

    /** 启动审批并回填 instanceId */
    private void launchApproval(AssetDepreciation e, AssetCard card) {
        var dto = approvalSupport.baseDTO(AssetApprovalSupport.BIZ_DEPRECIATION, String.valueOf(e.getId()),
                depreciationNo(e), "资产折旧审批 · " + (e.getAssetName() == null ? e.getCardNo() : e.getAssetName()), e.getCostCenter());
        dto.getFormData().put("depreciationId", String.valueOf(e.getId()));
        dto.getFormData().put("no", depreciationNo(e));
        dto.getFormData().put("cardNo", e.getCardNo());
        dto.getFormData().put("assetName", e.getAssetName() == null ? "" : e.getAssetName());
        dto.getFormData().put("period", e.getPeriod());
        dto.getFormData().put("amount", e.getAmount() == null ? "0" : e.getAmount().toPlainString());
        dto.getFormData().put("subject", e.getSubject() == null ? "" : e.getSubject());
        dto.getFormData().put("dept", e.getCostCenter() == null ? "" : e.getCostCenter());
        var inst = approvalSupport.launch(() -> dto);
        if (inst != null && inst.getId() != null) {
            e.setApprovalInstanceId(inst.getId());
            mapper.updateById(e);
        }
    }

    /** 折旧单号：cardNo|period 拼接，天然唯一，作为凭证 sourceNo 幂等键 */
    public static String depreciationNo(AssetDepreciation e) {
        return (e.getCardNo() == null ? "" : e.getCardNo()) + "|" + (e.getPeriod() == null ? "" : e.getPeriod());
    }

    private Long currentAccountId() {
        Long id = AccountContext.getAccountId();
        return id == null ? 0L : id;
    }

    private static String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
