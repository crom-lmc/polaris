package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.common.AssetErrorCode;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferBatchRequest;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.TransferSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCard;
import com.laimengchao.sso.asset.module.asset.entity.AssetTransfer;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCardMapper;
import com.laimengchao.sso.asset.module.asset.mapper.AssetTransferMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetTransferService;
import com.laimengchao.sso.asset.module.asset.support.AssetApprovalSupport;
import com.laimengchao.sso.asset.module.asset.support.AssetExtensionSupport;
import com.laimengchao.sso.asset.security.DataScopeService;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 资产调拨实现。 */
@Service
@RequiredArgsConstructor
public class AssetTransferServiceImpl implements AssetTransferService {

    private final AssetTransferMapper mapper;
    private final AssetCardMapper cardMapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;
    private final AssetApprovalSupport approvalSupport;

    @Override
    public PageResult<AssetTransfer> list(String keyword, String status, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status.trim();
        LambdaQueryWrapper<AssetTransfer> w = new LambdaQueryWrapper<>();
        // 可见范围 = 组织数据范围 ∪ 本人相关的调拨单（接收人/原保管人，不限状态）。
        // 调拨单 org_code 记的是建单人的组织，接收人常在别的组织；只按组织过滤会让接收人看不到单据。
        // 不限状态：确认后单据由 WAITING 变 CONFIRMED，接收人仍需能查到已确认的调拨记录。
        List<String> me = currentUserNames();
        w.and(visible -> {
            visible.and(scope -> dataScopeService.applyOrgScope(scope, AssetTransfer::getOrgCode));
            if (!me.isEmpty()) {
                visible.or(own -> own.in(AssetTransfer::getCustodian, me)
                        .or().in(AssetTransfer::getFromCustodian, me));
            }
        });
        if (kw != null) {
            w.and(i -> i.like(AssetTransfer::getNo, kw)
                    .or().like(AssetTransfer::getCardNo, kw)
                    .or().like(AssetTransfer::getAssetName, kw)
                    .or().like(AssetTransfer::getToDept, kw)
                    .or().like(AssetTransfer::getCustodian, kw)
                    .or().like(AssetTransfer::getFromCustodian, kw));
        }
        if (st != null) {
            w.eq(AssetTransfer::getStatus, st);
        }
        w.orderByDesc(AssetTransfer::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetTransfer create(TransferSaveRequest request) {
        AssetTransfer e = new AssetTransfer();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_TRANSFER));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        // 建单只生成待接收调拨单，不立即改卡片归属；由接收人本人确认后再 applyCard。
        e.setStatus("WAITING");
        if (e.getTransferDate() == null || e.getTransferDate().isBlank()) {
            e.setTransferDate(LocalDate.now().toString());
        }
        fillCardSnapshot(e);
        mapper.insert(e);
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<AssetTransfer> batchCreate(TransferBatchRequest request) {
        if (request == null || request.getCardNos() == null || request.getCardNos().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请至少选择一项资产");
        }
        String receiver = request.getToCustodian();
        if (receiver == null || receiver.isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "接收保管人不能为空");
        }
        String date = request.getTransferDate() == null || request.getTransferDate().isBlank()
                ? LocalDate.now().toString() : request.getTransferDate().trim();
        String org = support.resolveOrg(request.getOrgCode());
        List<AssetTransfer> created = new ArrayList<>();
        for (String cardNo : request.getCardNos()) {
            if (cardNo == null || cardNo.isBlank()) continue;
            AssetTransfer e = new AssetTransfer();
            e.setCardNo(cardNo.trim());
            e.setFromCustodian(request.getFromCustodian());
            e.setTransferDate(date);
            e.setToDept(request.getToDept());
            e.setToCostCenter(request.getToCostCenter());
            e.setCustodian(receiver);
            e.setOrgName(request.getOrgName());
            e.setOrgCode(org);
            e.setStatus("WAITING");
            e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_TRANSFER));
            fillCardSnapshot(e);
            mapper.insert(e);
            created.add(e);
        }
        return created;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetTransfer update(String id, TransferSaveRequest request) {
        AssetTransfer old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        if ("CONFIRMED".equals(old.getStatus())) {
            throw new BizException(AssetErrorCode.CARD_STATUS_INVALID, "已确认的调拨单不可修改");
        }
        AssetTransfer e = new AssetTransfer();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setNo(old.getNo());
        e.setStatus(old.getStatus());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        fillCardSnapshot(e);
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetTransfer confirm(String id) {
        AssetTransfer e = support.require(mapper, id);
        if (!"WAITING".equals(e.getStatus())) {
            throw new BizException(AssetErrorCode.CARD_STATUS_INVALID, "该调拨单不是待接收状态");
        }
        // 只能由接收保管人本人确认：ast_transfer 只存接收人姓名，按姓名/登录名双口径比对。
        // 这里用本人身份校验代替组织范围校验：单据 org_code 是建单人组织，接收人可能跨组织，
        // 若仍按 assertCanAccessOrg 判断，接收人连自己待接收的单据都无法确认。
        String receiver = e.getCustodian();
        if (receiver == null || receiver.isBlank() || !currentUserNames().contains(receiver.trim())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能由接收人本人确认调拨");
        }
        e.setStatus("CONFIRMED");
        mapper.updateById(e);
        applyCard(e);
        return e;
    }

    /** 当前登录人的姓名/登录名双口径，用于「待我确认」的接收人身份比对。 */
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

    /** 建单/修改时从资产卡片带出快照字段，避免卡片后续变更导致单据漂移。 */
    private void fillCardSnapshot(AssetTransfer e) {
        AssetCard card = findCard(e.getCardNo());
        if (card == null) return;
        if (e.getAssetName() == null || e.getAssetName().isBlank()) e.setAssetName(card.getName());
        if (e.getFromCustodian() == null || e.getFromCustodian().isBlank()) e.setFromCustodian(card.getCustodian());
        if (e.getFromDept() == null || e.getFromDept().isBlank()) e.setFromDept(card.getDeptName());
    }

    private AssetCard findCard(String cardNo) {
        if (cardNo == null || cardNo.isBlank()) return null;
        return cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, cardNo.trim()).last("limit 1"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        support.softDelete(mapper, id, AssetTransfer::getOrgCode);
    }

    private void applyCard(AssetTransfer e) {
        AssetCard card = cardMapper.selectOne(new LambdaQueryWrapper<AssetCard>()
                .eq(AssetCard::getAssetNo, e.getCardNo() == null ? "" : e.getCardNo().trim())
                .last("limit 1"));
        if (card == null) {
            return;
        }
        card.setDeptName(e.getToDept());
        card.setCustodian(e.getCustodian());
        cardMapper.updateById(card);
    }
}
