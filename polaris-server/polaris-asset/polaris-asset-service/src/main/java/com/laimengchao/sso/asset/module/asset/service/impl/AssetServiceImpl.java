package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.asset.common.AssetErrorCode;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests;
import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumable;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableOut;
import com.laimengchao.sso.asset.module.asset.entity.AssetInbound;
import com.laimengchao.sso.asset.module.asset.entity.AssetUse;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetConsumableMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetConsumableOutMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetInboundMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetUseMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetService;
import com.laimengchao.sso.asset.module.asset.support.AssetNoticeSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.contract.client.api.AcceptanceApi;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 资产中心一期实现：所有单据 org_code 走数据范围；入库来自合同验收，不手工造来源。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AssetServiceImpl implements AssetService {

    private final AssetCardMapper cardMapper;
    private final AssetInboundMapper inboundMapper;
    private final AssetUseMapper useMapper;
    private final AssetConsumableMapper consumableMapper;
    private final AssetConsumableOutMapper consumableOutMapper;
    private final DataScopeService dataScopeService;
    private final com.laimengchao.sso.asset.common.BizNoService bizNoService;
    private final AssetNoticeSupport noticeSupport;
    private final AcceptanceApi acceptanceApi;

    @Value("${asset.web-base-url:http://localhost:5193}")
    private String webBaseUrl;

    @Override
    public PageResult<AssetCard> listCards(String keyword, String status, String category, long current, long size) {
        LambdaQueryWrapper<AssetCard> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetCard::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetCard::getAssetNo, kw).or().like(AssetCard::getName, kw)
                    .or().like(AssetCard::getCustodian, kw));
        }
        if (status != null && !status.isBlank()) q.eq(AssetCard::getStatus, status.trim());
        if (category != null && !category.isBlank()) q.eq(AssetCard::getCategory, category.trim());
        q.orderByDesc(AssetCard::getCreatedAt);
        Page<AssetCard> page = cardMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public PageResult<AssetInbound> listInbounds(String keyword, String status, long current, long size) {
        LambdaQueryWrapper<AssetInbound> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetInbound::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetInbound::getNo, kw).or().like(AssetInbound::getAcceptNo, kw)
                    .or().like(AssetInbound::getItemName, kw));
        }
        if (status != null && !status.isBlank()) q.eq(AssetInbound::getStatus, status.trim());
        q.orderByDesc(AssetInbound::getCreatedAt);
        Page<AssetInbound> page = inboundMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public PageResult<AssetUse> listUses(String keyword, String status, long current, long size) {
        LambdaQueryWrapper<AssetUse> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetUse::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetUse::getNo, kw).or().like(AssetUse::getCardNo, kw)
                    .or().like(AssetUse::getApplicantName, kw));
        }
        if (status != null && !status.isBlank()) q.eq(AssetUse::getStatus, status.trim());
        q.orderByDesc(AssetUse::getCreatedAt);
        Page<AssetUse> page = useMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public PageResult<AssetConsumable> listConsumables(String keyword, long current, long size) {
        LambdaQueryWrapper<AssetConsumable> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetConsumable::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetConsumable::getName, kw).or().like(AssetConsumable::getCategory, kw));
        }
        q.orderByDesc(AssetConsumable::getCreatedAt);
        Page<AssetConsumable> page = consumableMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public PageResult<AssetConsumableOut> listConsumableOuts(String keyword, long current, long size) {
        LambdaQueryWrapper<AssetConsumableOut> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetConsumableOut::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetConsumableOut::getNo, kw).or().like(AssetConsumableOut::getItemName, kw));
        }
        q.orderByDesc(AssetConsumableOut::getCreatedAt);
        Page<AssetConsumableOut> page = consumableOutMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public AssetCard detailCard(String id) {
        AssetCard row = requireCard(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCard createCard(AssetRequests.CardSaveRequest req) {
        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "资产名称不能为空");
        }
        AssetCard row = new AssetCard();
        row.setAssetNo(bizNoService.next(BizNoServiceImpl.TABLE_ARTICLE));
        applyCard(row, req);
        row.setStatus(req.getStatus() == null || req.getStatus().isBlank() ? "IDLE" : req.getStatus());
        row.setSourceNo("MIGRATION");
        if (row.getOrgCode() == null || row.getOrgCode().isBlank()) row.setOrgCode(scopeRoot());
        requireOrg(row.getOrgCode());
        cardMapper.insert(row);
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCard updateCard(String id, AssetRequests.CardSaveRequest req) {
        AssetCard row = requireCard(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if ("DISPOSED".equals(row.getStatus())) throw new BizException(AssetErrorCode.CARD_STATUS_INVALID);
        applyCard(row, req);
        cardMapper.updateById(row);
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetInbound createInbound(AssetRequests.InboundSaveRequest req) {
        if (req == null || req.getAcceptNo() == null || !req.getAcceptNo().startsWith("JD-")) {
            throw new BizException(AssetErrorCode.ACCEPTANCE_REQUIRED);
        }
        // 服务端防线：只有采购合同且物料属于硬件设备类的验收单能生成资产卡片。
        var matched = acceptanceOptions().stream()
                .filter(o -> req.getAcceptNo().trim().equals(o.getNo()) && o.isInboundEligible())
                .findFirst().orElse(null);
        if (matched == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅采购合同的资产类验收单可入库，耗材与服务验收单请走领用/费用流程");
        }
        // 转固金额口径：卡片原值 = 本批验收到货金额，不取前端手填的付款计划金额。
        BigDecimal acceptedAmount = matched.getAmount();
        if (acceptedAmount == null || acceptedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "验收单到货金额未确认，不能转固入库");
        }
        if (req.getItemName() == null || req.getItemName().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "入库物品不能为空");
        }
        int qty = req.getQty() == null || req.getQty() <= 0 ? 1 : req.getQty();
        if (qty > 50) throw new BizException(ErrorCode.PARAM_ERROR, "单张入库单最多登记 50 件资产");
        String org = req.getOrgCode() == null || req.getOrgCode().isBlank() ? scopeRoot() : req.getOrgCode();
        requireOrg(org);
        AssetInbound inbound = new AssetInbound();
        inbound.setNo(bizNoService.next(BizNoServiceImpl.TABLE_TOPIC));
        inbound.setAcceptNo(req.getAcceptNo().trim());
        inbound.setContractNo(req.getContractNo());
        inbound.setItemName(req.getItemName().trim());
        inbound.setSpec(req.getSpec());
        inbound.setUnit(req.getUnit());
        inbound.setQty(qty);
        inbound.setAmount(acceptedAmount);
        inbound.setSupplierName(req.getSupplierName());
        inbound.setStatus("INBOUNDED");
        inbound.setOrgCode(org);
        inboundMapper.insert(inbound);
        BigDecimal perCard = acceptedAmount.divide(BigDecimal.valueOf(qty), 2, java.math.RoundingMode.HALF_UP);
        for (int i = 0; i < qty; i++) {
            AssetCard card = new AssetCard();
            card.setAssetNo(bizNoService.next(BizNoServiceImpl.TABLE_ARTICLE));
            card.setName(inbound.getItemName());
            card.setCategory("CONTRACT");
            card.setSpec(inbound.getSpec());
            card.setUnit(inbound.getUnit());
            // 尾差挂最后一张卡，保证一物一卡合计等于验收到货金额
            card.setOriginalValue(i == qty - 1
                    ? acceptedAmount.subtract(perCard.multiply(BigDecimal.valueOf(qty - 1)))
                    : perCard);
            card.setDeptName("待分配");
            card.setCustodian("");
            card.setStatus("IDLE");
            card.setSourceNo(inbound.getNo());
            card.setAcceptNo(inbound.getAcceptNo());
            card.setContractNo(inbound.getContractNo());
            card.setOrgCode(org);
            cardMapper.insert(card);
        }
        sendNotice("asset.inbound.created", inbound.getNo(), inbound.getItemName(), null, "detail?id=" + inbound.getId());
        return inbound;
    }

    @Override
    public List<AssetResponses.AcceptanceOptionResponse> acceptanceOptions() {
        // internal Feign 不携带登录态，显式把当前账号交给合同侧解析数据范围；
        // 合同侧同一次调用批量补齐合同往来单位与物料档案，资产侧不再逐行回查。
        var resp = acceptanceApi.list(AccountContext.getAccountId());
        if (resp == null || !resp.ok() || resp.getData() == null) return List.of();
        return resp.getData().stream().map(a -> {
            AssetResponses.AcceptanceOptionResponse option = new AssetResponses.AcceptanceOptionResponse();
            option.setNo(a.getNo());
            option.setContractNo(a.getContractNo());
            option.setSupplierName(a.getSupplierName());
            option.setItemName(a.getItemName());
            option.setSpec(a.getSpec());
            option.setUnit(a.getUnit());
            option.setQty(a.getQty());
            option.setAmount(a.getAmount());
            option.setDate(a.getDate());
            option.setCategoryCode(a.getCategoryCode());
            option.setCategoryName(a.getCategoryName());
            option.setInboundEligible(a.isInboundEligible());
            option.setInboundLabel(a.getInboundLabel());
            return option;
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetUse createUse(AssetRequests.UseSaveRequest req) {
        if (req == null || req.getCardNo() == null || req.getCardNo().isBlank()) {
            throw new BizException(AssetErrorCode.CARD_NOT_FOUND);
        }
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, req.getCardNo().trim()).last("limit 1"));
        if (card == null) throw new BizException(AssetErrorCode.CARD_NOT_FOUND);
        dataScopeService.assertCanAccessOrg(card.getOrgCode());
        if (!"IDLE".equals(card.getStatus())) throw new BizException(AssetErrorCode.CARD_STATUS_INVALID);
        AssetUse row = new AssetUse();
        row.setNo(bizNoService.next(BizNoServiceImpl.TABLE_USE));
        row.setCardNo(card.getAssetNo());
        row.setAssetName(card.getName());
        row.setApplicantName(req.getApplicantName() == null || req.getApplicantName().isBlank()
                ? AccountContext.getUsername() : req.getApplicantName());
        row.setDeptName(req.getDeptName());
        row.setUseDate(req.getUseDate() == null || req.getUseDate().isBlank()
                ? LocalDate.now().toString() : req.getUseDate());
        row.setStatus("IN_USE");
        row.setOrgCode(card.getOrgCode());
        useMapper.insert(row);
        card.setStatus("IN_USE");
        card.setCustodian(row.getApplicantName());
        cardMapper.updateById(card);
        sendNotice("asset.use.created", row.getNo(), row.getAssetName(), row.getApplicantName(), "detail?id=" + row.getId());
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnUse(String id) {
        AssetUse row = requireUse(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        if (!"IN_USE".equals(row.getStatus())) throw new BizException(AssetErrorCode.CARD_STATUS_INVALID);
        row.setStatus("RETURNED");
        row.setReturnDate(LocalDate.now().toString());
        useMapper.updateById(row);
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, row.getCardNo()).last("limit 1"));
        if (card != null) {
            card.setStatus("IDLE");
            card.setCustodian("");
            cardMapper.updateById(card);
        }
        sendNotice("asset.use.returned", row.getNo(), row.getAssetName(), row.getApplicantName(), "detail?id=" + row.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetConsumable createConsumable(AssetRequests.ConsumableSaveRequest req) {
        if (req == null || req.getName() == null || req.getName().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "物品名称不能为空");
        }
        AssetConsumable row = new AssetConsumable();
        row.setName(req.getName().trim());
        row.setCategory(req.getCategory());
        row.setSpec(req.getSpec());
        row.setUnit(req.getUnit());
        row.setStock(req.getStock() == null ? 0 : req.getStock());
        row.setThreshold(req.getThreshold() == null ? 5 : req.getThreshold());
        row.setOrgCode(req.getOrgCode() == null || req.getOrgCode().isBlank() ? scopeRoot() : req.getOrgCode());
        requireOrg(row.getOrgCode());
        consumableMapper.insert(row);
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetConsumableOut consumableOut(AssetRequests.ConsumableOutSaveRequest req) {
        if (req == null || req.getItemId() == null || req.getQty() == null || req.getQty() <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择物品并填写正确数量");
        }
        AssetConsumable item = consumableMapper.selectById(req.getItemId());
        if (item == null) throw new BizException(AssetErrorCode.CONSUMABLE_NOT_FOUND);
        dataScopeService.assertCanAccessOrg(item.getOrgCode());
        if (item.getStock() == null || item.getStock() < req.getQty()) {
            throw new BizException(AssetErrorCode.STOCK_NOT_ENOUGH);
        }
        item.setStock(item.getStock() - req.getQty());
        consumableMapper.updateById(item);
        String feeNo = bizNoService.next(BizNoServiceImpl.TABLE_CONSUMABLE_OUT);
        AssetConsumableOut row = new AssetConsumableOut();
        row.setNo(feeNo);
        row.setItemId(item.getId());
        row.setItemName(item.getName());
        row.setQty(req.getQty());
        row.setApplicantName(req.getApplicantName() == null || req.getApplicantName().isBlank()
                ? AccountContext.getUsername() : req.getApplicantName());
        row.setDeptName(req.getDeptName());
        row.setExpenseNo(feeNo);
        row.setVoucherNo("");
        row.setOrgCode(item.getOrgCode());
        consumableOutMapper.insert(row);
        return row;
    }

    @Override
    public AssetResponses.DashboardResponse dashboard() {
        LambdaQueryWrapper<AssetCard> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetCard::getOrgCode);
        List<AssetCard> cards = cardMapper.selectList(q);
        BigDecimal gross = cards.stream().map(AssetCard::getOriginalValue)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        AssetResponses.DashboardResponse out = new AssetResponses.DashboardResponse();
        out.setCardCount(cards.size());
        out.setGross(gross);
        out.setIdle(cards.stream().filter(c -> "IDLE".equals(c.getStatus())).count());
        out.setInUse(cards.stream().filter(c -> "IN_USE".equals(c.getStatus())).count());
        out.setDisposed(cards.stream().filter(c -> "DISPOSED".equals(c.getStatus())).count());
        return out;
    }

    private void applyCard(AssetCard row, AssetRequests.CardSaveRequest req) {
        row.setName(req.getName());
        row.setCategory(req.getCategory());
        row.setSpec(req.getSpec());
        row.setUnit(req.getUnit());
        row.setOriginalValue(req.getOriginalValue() == null ? BigDecimal.ZERO : req.getOriginalValue());
        row.setDeptName(req.getDeptName());
        row.setCustodian(req.getCustodian());
        row.setVoucherNo(req.getVoucherNo());
        if (req.getOrgCode() != null && !req.getOrgCode().isBlank()) row.setOrgCode(req.getOrgCode());
    }

    private AssetCard requireCard(String id) {
        AssetCard row = null;
        try {
            row = id == null || id.isBlank() ? null : cardMapper.selectById(Long.valueOf(id));
        } catch (NumberFormatException ignored) {
            row = null;
        }
        if (row == null) throw new BizException(AssetErrorCode.CARD_NOT_FOUND);
        return row;
    }

    private AssetUse requireUse(String id) {
        AssetUse row = null;
        try {
            row = id == null || id.isBlank() ? null : useMapper.selectById(Long.valueOf(id));
        } catch (NumberFormatException ignored) {
            row = null;
        }
        if (row == null) throw new BizException(AssetErrorCode.USE_NOT_FOUND);
        return row;
    }

    private void requireOrg(String org) {
        if (org == null || org.isBlank()) throw new BizException(AssetErrorCode.ORG_REQUIRED);
    }

    private String scopeRoot() {
        String scope = dataScopeService.currentScopeCode();
        return scope == null || scope.isBlank() ? "" : scope.split(",")[0].trim();
    }

    /** 站内消息：规则接收人优先，未配置则发给当前操作人；失败不影响主流程（由 noticeSupport 兜底）。 */
    private void sendNotice(String ruleCode, String no, String title, String applicantName, String detailPath) {
        java.util.List<Long> receivers = noticeSupport.receivers(ruleCode);
        String link = webBaseUrl + "/" + detailPath;
        java.util.Map<String, String> vars = new java.util.LinkedHashMap<>();
        vars.put("no", no == null ? "" : no);
        vars.put("title", title == null ? "" : title);
        vars.put("link", link);
        String safeTitle = title == null ? "" : title;
        noticeSupport.sendBatch(ruleCode, receivers, "ASSET", no, no,
                applicantName == null ? "" : applicantName, safeTitle, link, vars);
    }
}
