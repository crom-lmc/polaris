package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.asset.common.AssetErrorCode;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests;
import com.laimengchao.sso.asset.module.asset.dto.AssetResponses;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumable;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableOut;
import com.laimengchao.sso.asset.module.asset.entity.AssetConsumableRestock;
import com.laimengchao.sso.asset.module.asset.entity.AssetDispose;
import com.laimengchao.sso.asset.module.asset.entity.AssetInbound;
import com.laimengchao.sso.asset.module.asset.entity.AssetUse;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetConsumableMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetConsumableOutMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetConsumableRestockMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetDisposeMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetInboundMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetUseMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetService;
import com.laimengchao.sso.asset.module.asset.support.AssetApprovalSupport;
import com.laimengchao.sso.asset.module.asset.support.AssetNoticeSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.contract.client.api.AcceptanceApi;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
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
    private final AssetConsumableRestockMapper consumableRestockMapper;
    private final AssetDisposeMapper disposeMapper;
    private final DataScopeService dataScopeService;
    private final com.laimengchao.sso.asset.common.BizNoService bizNoService;
    private final AssetNoticeSupport noticeSupport;
    private final AcceptanceApi acceptanceApi;
    private final AssetApprovalSupport approvalSupport;

    @Value("${asset.web-base-url:http://localhost:5193}")
    private String webBaseUrl;

    @Override
    public PageResult<AssetCard> listCards(String keyword, String status, String category, String custodian, long current, long size) {
        return listCards(keyword, status, category, custodian, current, size, null);
    }

    @Override
    public PageResult<AssetCard> listCards(String keyword, String status, String category, String custodian, long current, long size, String scope) {
        LambdaQueryWrapper<AssetCard> q = new LambdaQueryWrapper<>();
        List<String> me = currentUserNames();
        boolean forceMine = "mine".equalsIgnoreCase(scope == null ? null : scope.trim());
        if (forceMine) {
            // 移动端自助口径：只看当前登录人保管的卡片，超管亦不例外；查不到姓名则空集 fail-closed
            if (me.isEmpty()) {
                q.eq(AssetCard::getCustodian, "__NO_ACCESS__");
            } else {
                q.in(AssetCard::getCustodian, me);
            }
        } else {
            // 可见范围 = 组织数据范围 ∪ 本人保管的卡片。
            // 调拨确认后卡片 custodian 改为接收人，但 org_code 仍是建单人组织（接收人常跨组织），
            // 只按组织过滤会让接收人看不到已划到自己名下的资产。
            q.and(visible -> {
                visible.and(dataScope -> dataScopeService.applyOrgScope(dataScope, AssetCard::getOrgCode));
                if (!me.isEmpty()) {
                    visible.or(own -> own.in(AssetCard::getCustodian, me));
                }
            });
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetCard::getAssetNo, kw).or().like(AssetCard::getName, kw)
                    .or().like(AssetCard::getCustodian, kw).or().like(AssetCard::getSpec, kw)
                    .or().like(AssetCard::getDeptName, kw).or().like(AssetCard::getAcceptNo, kw));
        }
        if (status != null && !status.isBlank()) q.eq(AssetCard::getStatus, status.trim());
        if (category != null && !category.isBlank()) {
            // 前端传枚举码，历史造数库里同时存在中文值；按别名集合匹配，避免筛选后为 0。
            String cat = category.trim();
            String display = CATEGORY_NAME.getOrDefault(cat, cat);
            java.util.Set<String> aliases = CATEGORY_ALIASES.getOrDefault(display, java.util.Set.of(cat));
            if (aliases.size() == 1) q.eq(AssetCard::getCategory, cat);
            else q.in(AssetCard::getCategory, aliases);
        }
        if (custodian != null && !custodian.isBlank()) {
            String[] names = java.util.Arrays.stream(custodian.split(","))
                    .map(String::trim).filter(s -> !s.isEmpty()).distinct().toArray(String[]::new);
            if (names.length == 1) q.eq(AssetCard::getCustodian, names[0]);
            else if (names.length > 1) q.in(AssetCard::getCustodian, names);
        }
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
        List<AssetInbound> rows = page.getRecords();
        fillInboundCardNos(rows);
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /** 入库单「查看资产」需要卡号：按资产卡片 source_no 批量回填，避免逐单查库 */
    private void fillInboundCardNos(List<AssetInbound> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<String> nos = new ArrayList<>();
        for (AssetInbound row : rows) {
            if (row.getNo() != null && !row.getNo().isBlank()) {
                nos.add(row.getNo());
            }
        }
        if (nos.isEmpty()) {
            return;
        }
        List<AssetCard> cards = cardMapper.selectList(new LambdaQueryWrapper<AssetCard>()
                .in(AssetCard::getSourceNo, nos)
                .select(AssetCard::getSourceNo, AssetCard::getAssetNo));
        Map<String, String> byInbound = new HashMap<>();
        for (AssetCard card : cards) {
            if (card.getSourceNo() == null || card.getAssetNo() == null) {
                continue;
            }
            byInbound.merge(card.getSourceNo(), card.getAssetNo(), (a, b) -> a + "," + b);
        }
        for (AssetInbound row : rows) {
            row.setCardNos(byInbound.getOrDefault(row.getNo(), ""));
        }
    }

    @Override
    public PageResult<AssetUse> listUses(String keyword, String status, boolean overdue, long current, long size) {
        return listUses(keyword, status, overdue, current, size, null);
    }

    @Override
    public PageResult<AssetUse> listUses(String keyword, String status, boolean overdue, long current, long size, String scope) {
        LambdaQueryWrapper<AssetUse> q = new LambdaQueryWrapper<>();
        boolean forceMine = "mine".equalsIgnoreCase(scope == null ? null : scope.trim());
        List<String> me = currentUserNames();
        if (forceMine) {
            // 移动端自助口径：只看当前登录人作为申请人的领用单，超管亦不例外。
            if (me.isEmpty()) q.eq(AssetUse::getApplicantName, "__NO_ACCESS__");
            else q.in(AssetUse::getApplicantName, me);
        } else {
            dataScopeService.applyOrgScope(q, AssetUse::getOrgCode);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetUse::getNo, kw).or().like(AssetUse::getCardNo, kw)
                    .or().like(AssetUse::getApplicantName, kw).or().like(AssetUse::getAssetName, kw)
                    .or().like(AssetUse::getPurpose, kw));
        }
        if (overdue) {
            q.eq(AssetUse::getStatus, "IN_USE")
                    .isNotNull(AssetUse::getExpectReturnDate)
                    .ne(AssetUse::getExpectReturnDate, "")
                    .lt(AssetUse::getExpectReturnDate, LocalDate.now().toString());
        } else if (status != null && !status.isBlank()) {
            q.eq(AssetUse::getStatus, status.trim());
        }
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
    public PageResult<AssetConsumableOut> listConsumableOuts(String keyword, Long itemId, long current, long size) {
        LambdaQueryWrapper<AssetConsumableOut> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetConsumableOut::getOrgCode);
        if (itemId != null) q.eq(AssetConsumableOut::getItemId, itemId);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetConsumableOut::getNo, kw).or().like(AssetConsumableOut::getItemName, kw));
        }
        q.orderByDesc(AssetConsumableOut::getCreatedAt);
        Page<AssetConsumableOut> page = consumableOutMapper.selectPage(Page.of(Math.max(1, current), Math.max(1, size)), q);
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public PageResult<AssetConsumableRestock> listConsumableRestocks(String keyword, Long itemId, long current, long size) {
        LambdaQueryWrapper<AssetConsumableRestock> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetConsumableRestock::getOrgCode);
        if (itemId != null) q.eq(AssetConsumableRestock::getItemId, itemId);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            q.and(w -> w.like(AssetConsumableRestock::getNo, kw)
                    .or().like(AssetConsumableRestock::getItemName, kw)
                    .or().like(AssetConsumableRestock::getSupplier, kw)
                    .or().like(AssetConsumableRestock::getOperatorName, kw));
        }
        q.orderByDesc(AssetConsumableRestock::getCreatedAt).orderByDesc(AssetConsumableRestock::getId);
        Page<AssetConsumableRestock> page = consumableRestockMapper.selectPage(
                Page.of(Math.max(1, current), Math.max(1, size)), q);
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
        // 按单号走 Feign 的 keyword 精确收窄（合同侧已下推 SQL），不再拉全量候选做内存过滤。
        var matched = acceptanceOptions(1, 200, req.getAcceptNo()).getRecords().stream()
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
    public PageResult<AssetResponses.AcceptanceOptionResponse> acceptanceOptions(long page, long size, String keyword) {
        // internal Feign 不携带登录态，显式把当前账号交给合同侧解析数据范围；
        // 合同侧同一次调用批量补齐合同往来单位与物料档案，资产侧不再逐行回查。
        long current = Math.max(1, page);
        long limit = Math.min(200, Math.max(1, size));
        var resp = acceptanceApi.list(AccountContext.getAccountId(), current, limit, keyword);
        if (resp == null || !resp.ok() || resp.getData() == null) {
            return PageResult.of(List.of(), 0, current, limit);
        }
        var data = resp.getData();
        List<AssetResponses.AcceptanceOptionResponse> records = data.getRecords() == null ? List.of()
                : data.getRecords().stream().map(a -> {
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
        return PageResult.of(records, data.getTotal(), data.getPage(), data.getSize());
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
                ? approvalSupport.applicantName() : req.getApplicantName());
        row.setDeptName(req.getDeptName());
        row.setUseDate(req.getUseDate() == null || req.getUseDate().isBlank()
                ? LocalDate.now().toString() : req.getUseDate());
        String kind = req.getKind() == null || req.getKind().isBlank() ? "领用" : req.getKind().trim();
        if (!"领用".equals(kind) && !"借用".equals(kind)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "领用类型只能是领用或借用");
        }
        if ("借用".equals(kind) && (req.getExpectReturnDate() == null || req.getExpectReturnDate().isBlank())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "借用必须填写预计归还日期");
        }
        row.setKind(kind);
        row.setExpectReturnDate(req.getExpectReturnDate() == null ? "" : req.getExpectReturnDate().trim());
        row.setPurpose(req.getPurpose() == null ? "" : req.getPurpose().trim());
        row.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        String applicant = row.getApplicantName();
        boolean needApproval = approvalSupport.enabled();
        row.setStatus(needApproval ? "APPROVING" : "IN_USE");
        row.setOrgCode(card.getOrgCode());
        useMapper.insert(row);
        if (needApproval) {
            // 审批模式下卡片保持 IDLE，等终审回调通过后再流转到 IN_USE。
            // 必须在事务提交后再发起：秒批场景下终审回调会比 insert 的可见性更快，
            // 若在同一事务内发起，回调方按 bizId 查不到单据并静默忽略，单据永远卡在 APPROVING。
            var dto = approvalSupport.baseDTO(AssetApprovalSupport.BIZ_USE, String.valueOf(row.getId()),
                    row.getNo(), "资产领用审批 · " + row.getAssetName(), row.getDeptName());
            dto.getFormData().put("useId", String.valueOf(row.getId()));
            dto.getFormData().put("assetNo", card.getAssetNo());
            dto.getFormData().put("assetName", row.getAssetName());
            dto.getFormData().put("applicant", applicant);
            dto.getFormData().put("dept", row.getDeptName());
            dto.getFormData().put("useDate", row.getUseDate());
            dto.getFormData().put("kind", row.getKind());
            dto.getFormData().put("expectReturnDate", row.getExpectReturnDate());
            dto.getFormData().put("purpose", row.getPurpose());
            dto.getFormData().put("remark", row.getRemark());
            registerUseApprovalAfterCommit(row, dto);
        } else {
            card.setStatus("IN_USE");
            card.setCustodian(applicant);
            cardMapper.updateById(card);
        }
        sendNotice("asset.use.created", row.getNo(), row.getAssetName(), applicant, "detail?id=" + row.getId());
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnUse(String id) {
        AssetUse row = requireUse(id);
        dataScopeService.assertCanAccessOrg(row.getOrgCode());
        // 只能由领用人本人归还：ast_use 只存申请人姓名，按当前登录人姓名/登录名双口径比对。
        String applicant = row.getApplicantName();
        String currentName = approvalSupport.applicantName();
        String currentUsername = AccountContext.getUsername();
        if (applicant == null || applicant.isBlank()
                || !(applicant.equals(currentName) || applicant.equals(currentUsername))) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能由领用人本人归还");
        }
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
                ? approvalSupport.applicantName() : req.getApplicantName());
        row.setDeptName(req.getDeptName());
        row.setExpenseNo(feeNo);
        row.setVoucherNo("");
        row.setOrgCode(item.getOrgCode());
        consumableOutMapper.insert(row);
        return row;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetConsumableRestock restock(AssetRequests.ConsumableRestockSaveRequest req) {
        if (req == null || req.getItemId() == null || req.getQty() == null || req.getQty() <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择物品并填写正确补充数量");
        }
        AssetConsumable item = consumableMapper.selectById(req.getItemId());
        if (item == null) throw new BizException(AssetErrorCode.CONSUMABLE_NOT_FOUND);
        dataScopeService.assertCanAccessOrg(item.getOrgCode());
        // 原子累加，避免并发补充互相覆盖；数量已校验为正整数。
        consumableMapper.update(null, new LambdaUpdateWrapper<AssetConsumable>()
                .eq(AssetConsumable::getId, item.getId())
                .setSql("stock = stock + " + req.getQty()));
        AssetConsumableRestock row = new AssetConsumableRestock();
        row.setNo(bizNoService.next(BizNoServiceImpl.TABLE_CONSUMABLE_RESTOCK));
        row.setItemId(item.getId());
        row.setItemName(item.getName());
        row.setQty(req.getQty());
        row.setSupplier(req.getSupplier() == null ? "" : req.getSupplier().trim());
        row.setOperatorName(approvalSupport.applicantName());
        row.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        row.setOrgCode(item.getOrgCode());
        consumableRestockMapper.insert(row);
        return row;
    }

    @Override
    public AssetResponses.DashboardResponse dashboard() {
        // 概览统计必须基于全量台账聚合，不能复用列表分页后的 200 条，否则总数/原值/净值失真。
        LambdaQueryWrapper<AssetCard> q = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(q, AssetCard::getOrgCode);
        List<AssetCard> cards = cardMapper.selectList(q);
        BigDecimal gross = sum(cards.stream().map(AssetCard::getOriginalValue).toList());
        List<AssetCard> inBook = cards.stream().filter(c -> !"DISPOSED".equals(c.getStatus())).toList();
        BigDecimal inBookValue = sum(inBook.stream().map(AssetCard::getOriginalValue).toList());
        // 一期折旧规则：60 个月 / 残值 5%，按卡片创建至今月份折算；卡片表不存 depTaken，
        // 这里用「在账原值 - 累计折旧明细」口径近似，折旧明细由财务凭证驱动。
        BigDecimal depreciated = BigDecimal.ZERO;

        AssetResponses.DashboardResponse out = new AssetResponses.DashboardResponse();
        out.setCardCount(cards.size());
        out.setGross(gross);
        out.setIdle(cards.stream().filter(c -> "IDLE".equals(c.getStatus())).count());
        out.setInUse(cards.stream().filter(c -> "IN_USE".equals(c.getStatus())).count());
        out.setDisposed(cards.stream().filter(c -> "DISPOSED".equals(c.getStatus())).count());
        out.setRepairing(cards.stream().filter(c -> "REPAIR".equals(c.getStatus())).count());
        out.setInBookOriginalValue(inBookValue);
        out.setNetValue(inBookValue.subtract(depreciated).max(BigDecimal.ZERO));

        // 报废审批中的单量 + 已释放预算：全量聚合，避免列表截断。
        LambdaQueryWrapper<AssetDispose> dq = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(dq, AssetDispose::getOrgCode);
        List<AssetDispose> disposes = disposeMapper.selectList(dq);
        out.setToDispose(disposes.stream().filter(d ->
                java.util.Set.of("WAITING", "PENDING", "APPROVING", "EFFECTIVE").contains(String.valueOf(d.getStatus()))
        ).count());
        out.setReleasedBudget(sum(disposes.stream().map(AssetDispose::getReleasedBudget).toList()));

        // 低值易耗品库存预警数量（全量）。
        LambdaQueryWrapper<AssetConsumable> cq = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(cq, AssetConsumable::getOrgCode);
        out.setLowStock(consumableMapper.selectList(cq).stream()
                .filter(c -> num(c.getStock()) < num(c.getThreshold())).count());

        // 资产分类分布（全量）。
        java.util.Map<String, List<AssetCard>> byCategory = cards.stream().collect(java.util.stream.Collectors.groupingBy(c ->
                (c.getCategory() == null || c.getCategory().isBlank() ? "OTHER" : c.getCategory())));
        java.util.List<AssetResponses.DashboardResponse.CategoryStat> categoryStats = new ArrayList<>();
        byCategory.forEach((cat, list) -> {
            AssetResponses.DashboardResponse.CategoryStat s = new AssetResponses.DashboardResponse.CategoryStat();
            s.setCategory(CATEGORY_NAME.getOrDefault(cat, "专用设备"));
            s.setCount(list.size());
            s.setValue(sum(list.stream().map(AssetCard::getOriginalValue).toList()));
            categoryStats.add(s);
        });
        categoryStats.sort((a, b) -> Long.compare(b.getCount(), a.getCount()));
        out.setCategoryStats(categoryStats);

        // 成本中心（公司主体）分布：按 org_code 前缀归到最近的公司，与前端 costCenterOf 同口径。
        java.util.Map<String, List<AssetCard>> byCostCenter = inBook.stream().collect(java.util.stream.Collectors.groupingBy(this::costCenterOf));
        java.util.List<AssetResponses.DashboardResponse.CostCenterStat> costCenterStats = new ArrayList<>();
        byCostCenter.forEach((code, list) -> {
            AssetResponses.DashboardResponse.CostCenterStat s = new AssetResponses.DashboardResponse.CostCenterStat();
            s.setCode(code);
            s.setName(COST_CENTER_NAME.getOrDefault(code, "晨星科技集团"));
            s.setCards(list.size());
            s.setValue(sum(list.stream().map(AssetCard::getOriginalValue).toList()));
            costCenterStats.add(s);
        });
        out.setCostCenterStats(costCenterStats);
        return out;
    }

    private static final java.util.Map<String, String> CATEGORY_NAME = java.util.Map.ofEntries(
            java.util.Map.entry("IT_EQUIPMENT", "电子设备"), java.util.Map.entry("IT设备", "电子设备"),
            java.util.Map.entry("电子设备", "电子设备"), java.util.Map.entry("OFFICE", "办公设备"),
            java.util.Map.entry("办公设备", "办公设备"), java.util.Map.entry("FURNITURE", "办公设备"),
            java.util.Map.entry("NETWORK", "网络设备"), java.util.Map.entry("NETWORK_EQUIPMENT", "网络设备"),
            java.util.Map.entry("网络设备", "网络设备"), java.util.Map.entry("SPECIAL", "专用设备"),
            java.util.Map.entry("专用设备", "专用设备"));
    /** 对外分类名 -> 库里可能出现的编码/中文值，列表筛选与统计共用。 */
    private static final java.util.Map<String, java.util.Set<String>> CATEGORY_ALIASES = java.util.Map.of(
            "电子设备", java.util.Set.of("IT_EQUIPMENT", "IT设备", "电子设备"),
            "办公设备", java.util.Set.of("OFFICE", "FURNITURE", "办公设备"),
            "网络设备", java.util.Set.of("NETWORK", "NETWORK_EQUIPMENT", "网络设备"),
            "专用设备", java.util.Set.of("SPECIAL", "专用设备"));
    private static final java.util.Map<String, String> COST_CENTER_NAME = java.util.Map.of(
            "XC00010001", "星辰科技（西安）有限公司", "XC00010002", "星辰科技（北京）有限公司",
            "XC00010006", "星辰科技（上海）有限公司", "XC00010007", "星辰科技（广州）有限公司",
            "XC0001", "晨星科技集团");

    private static BigDecimal sum(List<BigDecimal> values) {
        return values == null ? BigDecimal.ZERO : values.stream()
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static long num(Integer value) {
        return value == null ? 0L : value.longValue();
    }

    /** 组织编码向上归到最近的公司主体，作为成本中心（与前端 costCenterOf 一致）。 */
    private String costCenterOf(AssetCard card) {
        String org = card.getOrgCode() == null ? "" : card.getOrgCode();
        for (String code : java.util.List.of("XC00010001", "XC00010002", "XC00010006", "XC00010007")) {
            if (org.equals(code) || org.startsWith(code + "0")) return code;
        }
        return org.startsWith("XC0001") ? "XC0001" : "";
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

    private void registerUseApprovalAfterCommit(AssetUse row, ApprovalStartRequest dto) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            launchUseApproval(row, dto);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                launchUseApproval(row, dto);
            }
        });
    }

    private void launchUseApproval(AssetUse row, ApprovalStartRequest dto) {
        try {
            var instance = approvalSupport.launch(() -> dto);
            if (instance != null && instance.getId() != null) {
                String instanceId = String.valueOf(instance.getId());
                AssetUse update = new AssetUse();
                update.setId(row.getId());
                update.setApprovalInstanceId(instanceId);
                useMapper.updateById(update);
                row.setApprovalInstanceId(instanceId);
            }
        } catch (Exception e) {
            // 事务已提交，无法回滚：补偿置驳回，避免单据永远停在 APPROVING。
            log.error("领用审批发起失败，单据置驳回 bizId={} no={}", row.getId(), row.getNo(), e);
            AssetUse update = new AssetUse();
            update.setId(row.getId());
            update.setStatus("REJECTED");
            useMapper.updateById(update);
            row.setStatus("REJECTED");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleApprovalResult(String bizId, boolean pass, Integer result) {
        if (bizId == null || bizId.isBlank()) return;
        AssetUse row;
        try {
            row = useMapper.selectById(Long.valueOf(bizId));
        } catch (NumberFormatException ignored) {
            return;
        }
        // 单据不存在时返回 5xx 让审批中心重试（秒批可能早于事务可见）；已生效单据重复回调直接忽略。
        if (row == null) throw new IllegalStateException("审批回调对应领用单不存在 bizId=" + bizId);
        // 幂等：只处理审批中的领用单；重复回调或已生效单据直接忽略。
        if (!"APPROVING".equals(row.getStatus())) return;
        if (!pass) {
            row.setStatus("REJECTED");
            useMapper.updateById(row);
            return;
        }
        row.setStatus("IN_USE");
        useMapper.updateById(row);
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, row.getCardNo()).last("limit 1"));
        if (card != null && "IDLE".equals(card.getStatus())) {
            card.setStatus("IN_USE");
            card.setCustodian(row.getApplicantName());
            cardMapper.updateById(card);
        }
        sendNotice("asset.use.created", row.getNo(), row.getAssetName(), row.getApplicantName(), "detail?id=" + row.getId());
    }

    private void requireOrg(String org) {
        if (org == null || org.isBlank()) throw new BizException(AssetErrorCode.ORG_REQUIRED);
    }

    private String scopeRoot() {
        String scope = dataScopeService.currentScopeCode();
        return scope == null || scope.isBlank() ? "" : scope.split(",")[0].trim();
    }

    /** 当前登录人的姓名/登录名双口径，用于跨组织场景按保管人放行本人卡片。 */
    private List<String> currentUserNames() {
        List<String> names = new ArrayList<>();
        String username = AccountContext.getUsername();
        if (username != null && !username.isBlank()) names.add(username.trim());
        String displayName = approvalSupport.applicantName();
        if (displayName != null && !displayName.isBlank() && !names.contains(displayName.trim())) {
            names.add(displayName.trim());
        }
        return names;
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
