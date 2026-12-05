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
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/** 资产报废处置实现。 */
@Service
@RequiredArgsConstructor
public class AssetDisposeServiceImpl implements AssetDisposeService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final AssetDisposeMapper mapper;
    private final AssetCardMapper cardMapper;
    private final AssetDepreciationMapper depreciationMapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;
    private final AssetApprovalSupport approvalSupport;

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
        // 原值核销与预算释放按一期口径 = 原值，审批通过后由 applyCard 再兜底。
        e.setWriteOffAmount(original);
        e.setReleasedBudget(original);

        if (approvalSupport.enabled() && !"DONE".equals(e.getStatus()) && !"DISPOSED".equals(e.getStatus())) {
            // 审批模式：处置单置 APPROVING，卡片保持原状态，终审回调通过后才置 DISPOSED。
            e.setStatus("APPROVING");
            mapper.insert(e);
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
            approvalSupport.launch(() -> dto);
        } else {
            mapper.insert(e);
            applyCard(e);
        }
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetDispose update(String id, DisposeSaveRequest request) {
        AssetDispose old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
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
        mapper.updateById(e);
        applyCard(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, AssetDispose::getOrgCode);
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
        // 幂等：只处理审批中的处置单。
        if (e == null || !"APPROVING".equals(e.getStatus())) return;
        if (!pass) {
            e.setStatus("REJECTED");
            mapper.updateById(e);
            return;
        }
        e.setStatus("DONE");
        applyCard(e);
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

    private void applyCard(AssetDispose e) {
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, e.getCardNo() == null ? "" : e.getCardNo().trim())
                .last("limit 1"));
        if (card == null) {
            return;
        }
        // 卡片状态只用字典四态；报废审批中用处置单 status 表达，禁止写 WAITING/DONE 到卡片。
        boolean done = "DONE".equals(e.getStatus()) || "DISPOSED".equals(e.getStatus());
        if (done) {
            card.setStatus("DISPOSED");
            // 口径：固定资产核销原值 = 释放预算 = 卡片原值；清理凭证金额(amount)按净值单列。
            BigDecimal original = e.getOriginalValue() != null ? e.getOriginalValue()
                    : (card.getOriginalValue() == null ? ZERO : card.getOriginalValue());
            if (e.getWriteOffAmount() == null || e.getWriteOffAmount().compareTo(ZERO) <= 0) {
                e.setWriteOffAmount(original);
            }
            if (e.getReleasedBudget() == null || e.getReleasedBudget().compareTo(ZERO) <= 0) {
                e.setReleasedBudget(original);
            }
            mapper.updateById(e);
        }
        card.setVoucherNo(e.getVoucherNo());
        cardMapper.updateById(card);
    }
}
