package com.laimengchao.sso.asset.module.asset.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laimengchao.sso.asset.common.BizNoService;
import com.laimengchao.sso.asset.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.CheckSaveRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetCheck;
import com.laimengchao.sso.asset.module.asset.mapper.AssetCheckMapper;
import com.laimengchao.sso.asset.module.asset.service.AssetCheckService;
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

import java.util.List;

/** 资产盘点实现：单据生命周期 + 审批回调；业务闭环（盘盈盘亏待办）由 AssetCheckFinanceService 承担。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetCheckServiceImpl implements AssetCheckService {

    /** 可删除状态：草稿 / 编辑中 / 已驳回 */
    private static final List<String> DELETABLE_STATUS = List.of("DRAFT", "EDITING", "REJECTED");

    private final AssetCheckMapper mapper;
    private final DataScopeService dataScopeService;
    private final BizNoService bizNoService;
    private final AssetExtensionSupport support;
    private final AssetApprovalSupport approvalSupport;
    private final ApprovalApi approvalApi;
    private final AssetTodoSupport todoSupport;

    @Override
    public PageResult<AssetCheck> list(String keyword, long current, long size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        LambdaQueryWrapper<AssetCheck> w = new LambdaQueryWrapper<>();
        dataScopeService.applyOrgScope(w, AssetCheck::getOrgCode);
        if (kw != null) {
            w.and(i -> i.like(AssetCheck::getNo, kw).or().like(AssetCheck::getCheckName, kw)
                    .or().like(AssetCheck::getScope, kw).or().like(AssetCheck::getChecker, kw));
        }
        w.orderByDesc(AssetCheck::getCreatedAt);
        return support.doList(mapper, w, current, size);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck create(CheckSaveRequest request) {
        validate(request);
        AssetCheck e = new AssetCheck();
        BeanUtils.copyProperties(request, e);
        e.setId(null);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_CHECK));
        e.setOrgCode(support.resolveOrg(e.getOrgCode()));
        applyDerived(e);
        e.setApplicantId(currentAccountId());
        e.setDept(e.getOrgName() == null ? "" : e.getOrgName());
        e.setFinanceStatus("NONE");
        e.setFinanceRetryCount(0);
        e.setFinanceError("");
        e.setLossTodo("NONE");
        if (approvalSupport.enabled()) {
            e.setStatus("APPROVING");
            mapper.insert(e);
            launchApproval(e);
        } else {
            e.setStatus("FINANCE_PROCESSING");
            e.setFinanceStatus("PENDING");
            mapper.insert(e);
        }
        todoSupport.created(AssetTodoSupport.BIZ_CHECK, AssetTodoSupport.RULE_CHECK,
                e.getId(), e.getNo(), e.getCheckName(), "/checks");
        return e;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck update(String id, CheckSaveRequest request) {
        validate(request);
        AssetCheck old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        if (!DELETABLE_STATUS.contains(old.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "当前状态不可修改盘点单");
        }
        AssetCheck e = new AssetCheck();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setNo(old.getNo());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        applyDerived(e);
        e.setApplicantId(old.getApplicantId());
        e.setDept(old.getDept());
        e.setApprovalInstanceId(old.getApprovalInstanceId());
        e.setFinanceStatus(old.getFinanceStatus());
        e.setFinanceError(old.getFinanceError());
        e.setFinanceRetryCount(old.getFinanceRetryCount());
        e.setLossTodo(old.getLossTodo());
        e.setStatus("EDITING");
        mapper.updateById(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        AssetCheck e = support.require(mapper, id);
        if (!canDelete(e)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅草稿、编辑中或已驳回状态可由制单人删除");
        }
        support.softDelete(mapper, id, AssetCheck::getOrgCode);
        todoSupport.deleted(AssetTodoSupport.BIZ_CHECK, e.getId());
    }

    @Override
    public boolean canDelete(AssetCheck e) {
        if (e == null || !DELETABLE_STATUS.contains(e.getStatus())) return false;
        Long current = AccountContext.getAccountId();
        if (current == null) return false;
        Long applicant = e.getApplicantId();
        if (applicant != null && applicant > 0) return applicant.equals(current);
        ApprovalInstanceResponse inst = approvalSupport.latest(String.valueOf(e.getId()), AssetApprovalSupport.BIZ_CHECK);
        return inst != null && current.equals(inst.getApplicantId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck resubmit(String id, CheckSaveRequest request) {
        AssetCheck old = support.require(mapper, id);
        dataScopeService.assertCanAccessOrg(old.getOrgCode());
        if (!"REJECTED".equals(old.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "仅已驳回状态可修改重提");
        }
        if (!canDelete(old)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅制单人可修改重提");
        }
        validate(request);
        AssetCheck e = new AssetCheck();
        BeanUtils.copyProperties(request, e);
        e.setId(old.getId());
        e.setNo(old.getNo());
        e.setOrgCode(support.keepOrg(e.getOrgCode(), old.getOrgCode()));
        applyDerived(e);
        e.setApplicantId(old.getApplicantId());
        e.setDept(old.getDept());
        e.setFinanceStatus("NONE");
        e.setFinanceError("");
        e.setFinanceRetryCount(0);
        e.setLossTodo("NONE");
        e.setStatus("APPROVING");
        mapper.updateById(e);
        launchApproval(e);
        return mapper.selectById(old.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssetCheck retryFinance(String id) {
        AssetCheck e = support.require(mapper, id);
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
        AssetCheck e = support.require(mapper, bizId);
        if (!"APPROVING".equals(e.getStatus())) return; // 幂等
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

    /** 启动审批并回填 instanceId */
    private void launchApproval(AssetCheck e) {
        var dto = approvalSupport.baseDTO(AssetApprovalSupport.BIZ_CHECK, String.valueOf(e.getId()),
                e.getNo(), "资产盘点审批 · " + e.getCheckName(), e.getDept());
        dto.getFormData().put("checkId", String.valueOf(e.getId()));
        dto.getFormData().put("checkName", e.getCheckName() == null ? "" : e.getCheckName());
        dto.getFormData().put("scope", e.getScope() == null ? "" : e.getScope());
        dto.getFormData().put("checker", e.getChecker() == null ? "" : e.getChecker());
        dto.getFormData().put("dept", e.getDept() == null ? "" : e.getDept());
        var inst = approvalSupport.launch(() -> dto);
        if (inst != null && inst.getId() != null) {
            e.setApprovalInstanceId(inst.getId());
            mapper.updateById(e);
        }
    }

    private void validate(CheckSaveRequest request) {
        if (request.getCheckName() == null || request.getCheckName().isBlank()) {
            throw new IllegalArgumentException("请填写盘点名称");
        }
        if (request.getPlanCount() == null || request.getPlanCount() < 0) {
            throw new IllegalArgumentException("应盘数必须大于或等于 0");
        }
        if (request.getActualCount() == null || request.getActualCount() < 0) {
            throw new IllegalArgumentException("实盘数必须大于或等于 0");
        }
    }

    /** 盘盈/盘亏服务端按应盘数、实盘数重算，不接受前端传入。 */
    private void applyDerived(AssetCheck e) {
        int plan = e.getPlanCount() == null ? 0 : e.getPlanCount();
        int actual = e.getActualCount() == null ? 0 : e.getActualCount();
        e.setPlanCount(plan);
        e.setActualCount(actual);
        e.setProfitCount(Math.max(actual - plan, 0));
        e.setLossCount(Math.max(plan - actual, 0));
    }

    private Long currentAccountId() {
        Long id = AccountContext.getAccountId();
        return id == null ? 0L : id;
    }
}
