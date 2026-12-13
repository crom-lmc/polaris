package com.laimengchao.sso.contract.module.contract.service.impl;

import com.laimengchao.sso.contract.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.contract.module.contract.service.PurchasePlanService;
import com.laimengchao.sso.contract.module.contract.service.ContractItemService;
import com.laimengchao.sso.contract.module.contract.service.ContractService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.contract.common.BizNoService;
import com.laimengchao.sso.contract.common.ContractErrorCode;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.entity.ContractHeader;
import com.laimengchao.sso.contract.module.contract.entity.ContractMaterial;
import com.laimengchao.sso.contract.module.contract.entity.ContractPurchasePlan;
import com.laimengchao.sso.contract.module.contract.entity.ContractPurchasePlanItem;
import com.laimengchao.sso.contract.module.contract.mapper.ContractMaterialMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractPurchasePlanItemMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractPurchasePlanMapper;
import com.laimengchao.sso.contract.module.contract.support.ContractApprovalInfoSupport;
import com.laimengchao.sso.contract.module.contract.support.ContractApprovalLauncher;
import com.laimengchao.sso.contract.module.contract.support.ContractAttachments;
import com.laimengchao.sso.contract.module.contract.support.ContractTodoSupport;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.contract.module.contract.vo.ContractVOs;
import com.laimengchao.sso.ehr.client.api.EhrOrgApi;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.contract.security.DataScopeService;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 采购计划：审批通过后转采购合同，明细带入合同清单。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PurchasePlanServiceImpl implements PurchasePlanService {

    private static final String APPROVED = "APPROVED";
    private static final String CONVERTED = "CONVERTED";
    private static final String DRAFT = "DRAFT";
    private static final String PENDING = "PENDING";
    private static final String REJECTED = "REJECTED";
    public static final String BIZ_PLAN = "contract.plan";

    private final ContractPurchasePlanMapper mapper;
    private final ContractPurchasePlanItemMapper itemMapper;
    private final ContractMaterialMapper materialMapper;
    private final BizNoService bizNoService;
    private final ContractService contractService;
    private final ContractItemService itemService;
    private final DataScopeService dataScopeService;
    private final FileApi fileApi;
    private final EhrOrgApi ehrOrgApi;
    private final ContractApprovalLauncher approvalLauncher;
    private final ContractApprovalInfoSupport approvalInfoSupport;
    private final ContractTodoSupport todoSupport;

    @Value("${contract.internal-base-url:http://127.0.0.1:9015}")
    private String internalBaseUrl;

    /**
     * 发起采购计划的默认申请人/需求部门。服务端按账号 ID 在 EHR 员工与组织树中反查，
     * 避免前端用 /api/auth/me 的雪花 ID 做本地匹配时丢精度导致部门静默为空。
     */
    @Override
    public ContractVOs.PurchasePlanProfileVO myProfile() {
        ContractVOs.PurchasePlanProfileVO vo = new ContractVOs.PurchasePlanProfileVO();
        Long accountId = AccountContext.getAccountId();
        if (accountId == null) {
            log.warn("采购计划默认部门解析失败：当前账号上下文为空");
            return vo;
        }
        String account = String.valueOf(accountId);
        Map<String, Object> emp = activeEmployees().stream()
                .filter(e -> account.equals(text(e.get("id"))))
                .findFirst().orElse(null);
        if (emp == null) {
            log.warn("采购计划默认部门解析失败：EHR 未找到账号 {} 对应的在职员工", account);
            return vo;
        }
        vo.setApplicant(text(emp.get("name")));
        String orgId = text(emp.get("orgId"));
        if (!StringUtils.hasText(orgId)) {
            log.warn("采购计划默认部门解析失败：账号 {} 对应员工未维护所属组织", account);
            return vo;
        }
        Map<String, Object> org = orgTree().stream()
                .filter(n -> orgId.equals(text(n.get("id"))))
                .findFirst().orElse(null);
        if (org == null) {
            log.warn("采购计划默认部门解析失败：EHR 组织 {} 不存在", orgId);
            return vo;
        }
        vo.setDept(text(org.get("name")));
        vo.setOrgCode(text(org.get("code")));
        return vo;
    }

    private List<Map<String, Object>> activeEmployees() {
        try {
            var resp = ehrOrgApi.activeEmployees();
            return resp != null && resp.ok() && resp.getData() != null ? resp.getData() : List.of();
        } catch (Exception e) {
            log.warn("采购计划默认申请人读取 EHR 在职员工失败：{}", e.getMessage());
            return List.of();
        }
    }

    private List<Map<String, Object>> orgTree() {
        try {
            var resp = ehrOrgApi.tree();
            return resp != null && resp.ok() && resp.getData() != null ? resp.getData() : List.of();
        } catch (Exception e) {
            log.warn("采购计划默认部门读取 EHR 组织树失败：{}", e.getMessage());
            return List.of();
        }
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    /** 列表与概览统计共用同一套筛选 + 数据范围，避免两处口径漂移 */
    private LambdaQueryWrapper<ContractPurchasePlan> queryWrapper(String no, String status, String keyword,
                                                                  LocalDate from, LocalDate to) {
        String kw = keyword == null ? "" : keyword.trim();
        LambdaQueryWrapper<ContractPurchasePlan> qw = new LambdaQueryWrapper<ContractPurchasePlan>()
                .eq(no != null && !no.isBlank(), ContractPurchasePlan::getNo, (no == null ? null : no.trim()))
                .eq(status != null && !status.isBlank(), ContractPurchasePlan::getStatus, (status == null ? null : status.trim()))
                .ge(from != null, ContractPurchasePlan::getCreatedAt, from == null ? null : from.atStartOfDay())
                .lt(to != null, ContractPurchasePlan::getCreatedAt, to == null ? null : to.plusDays(1).atStartOfDay())
                .and(!kw.isEmpty(), w -> w.like(ContractPurchasePlan::getTitle, kw)
                        .or().like(ContractPurchasePlan::getNo, kw)
                        .or().like(ContractPurchasePlan::getApplicant, kw));
        dataScopeService.applyOrgScope(qw, ContractPurchasePlan::getOrgCode);
        return qw;
    }

    public PageResult<ContractVOs.PurchasePlanVO> page(String no, String status, String keyword,
                                                        LocalDate from, LocalDate to, int page, int size) {
        LambdaQueryWrapper<ContractPurchasePlan> qw = queryWrapper(no, status, keyword, from, to)
                .orderByDesc(ContractPurchasePlan::getCreatedAt)
                .orderByDesc(ContractPurchasePlan::getId);
        Page<ContractPurchasePlan> p = mapper.selectPage(new Page<>(Math.max(page, 1), Math.max(size, 1)), qw);
        // 当前页明细一次批量查出，避免每行一次 SQL（N+1）
        Map<String, List<ContractPurchasePlanItem>> itemsByPlan = itemsOfBatch(
                p.getRecords().stream().map(ContractPurchasePlan::getNo).toList());
        return PageResult.of(p.getRecords().stream()
                        .map(e -> toVO(e, itemsByPlan.getOrDefault(e.getNo(), List.of())))
                        .toList(),
                p.getTotal(), p.getCurrent(), p.getSize());
    }

    @Override
    public ContractVOs.PurchasePlanSummaryVO summary(String no, String status, String keyword,
                                                      LocalDate from, LocalDate to) {
        // 概览统计必须基于当前筛选 + 数据范围的全量结果，不能复用列表分页后的当前页。
        List<ContractPurchasePlan> all = mapper.selectList(queryWrapper(no, status, keyword, from, to));
        ContractVOs.PurchasePlanSummaryVO out = new ContractVOs.PurchasePlanSummaryVO();
        out.setTotal(all.size());
        out.setPending(all.stream().filter(e -> PENDING.equals(e.getStatus())).count());
        out.setConverted(all.stream().filter(e -> CONVERTED.equals(e.getStatus())).count());
        // 金额是派生字段（主表不存），由明细表按 plan_no 聚合；分批 IN 查询避免超长 SQL
        BigDecimal amount = BigDecimal.ZERO;
        List<String> nos = all.stream().map(ContractPurchasePlan::getNo).toList();
        for (int i = 0; i < nos.size(); i += 500) {
            List<String> batch = nos.subList(i, Math.min(i + 500, nos.size()));
            amount = amount.add(itemMapper.selectList(new LambdaQueryWrapper<ContractPurchasePlanItem>()
                            .in(ContractPurchasePlanItem::getPlanNo, batch))
                    .stream().map(ContractPurchasePlanItem::getAmount)
                    .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        out.setAmount(amount);
        return out;
    }

    public ContractVOs.PurchasePlanVO detail(Long id) {
        return toVO(require(id));
    }

    public ContractPurchasePlan require(Long id) {
        ContractPurchasePlan entity = id == null ? null : mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ContractErrorCode.PLAN_NOT_FOUND);
        }
        dataScopeService.assertCanAccessOrg(entity.getOrgCode());
        return entity;
    }

    @Transactional(rollbackFor = Exception.class)
    public ContractVOs.PurchasePlanVO save(ContractRequests.PurchasePlanSaveRequest req) {
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "采购计划标题不能为空");
        }
        // 申请人/需求部门以服务端 EHR 反查为准（审批按部门名称取负责人），前端传值仅在 EHR 不可用时兜底
        ContractVOs.PurchasePlanProfileVO profile = myProfile();
        ContractPurchasePlan entity = new ContractPurchasePlan();
        entity.setNo(bizNoService.next(BizNoServiceImpl.TABLE_PURCHASE_PLAN));
        entity.setTitle(req.getTitle().trim());
        entity.setDept(StringUtils.hasText(profile.getDept()) ? profile.getDept() : nvl(req.getDept(), ""));
        entity.setApplicant(StringUtils.hasText(profile.getApplicant()) ? profile.getApplicant() : nvl(req.getApplicant(), ""));
        entity.setDate(req.getDate() == null ? java.time.LocalDate.now() : req.getDate());
        entity.setNeedDate(req.getNeedDate());
        entity.setStatus("DRAFT");
        entity.setOrgCode(orgCodeForSave(profile, req.getOrgCode()));
        entity.setFileIds(ContractAttachments.join(req.getFileIds()));
        entity.setCreatedAt(LocalDateTime.now());
        mapper.insert(entity);
        if (req.getItems() != null) {
            for (ContractRequests.PurchasePlanItemSaveRequest itemReq : req.getItems()) {
                insertItem(entity, itemReq);
            }
        }
        todoSupport.created(ContractTodoSupport.BIZ_PLAN, ContractTodoSupport.RULE_PLAN,
                entity.getId(), entity.getNo(), entity.getTitle(), "/purchase-plan");
        return toVO(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ContractRequests.PurchasePlanSaveRequest req) {
        ContractPurchasePlan entity = require(id);
        if (!DRAFT.equals(entity.getStatus()) && !REJECTED.equals(entity.getStatus())) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID, "仅草稿或已驳回的采购计划可修改");
        }
        if (req == null || req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "采购计划标题不能为空");
        }
        entity.setTitle(req.getTitle().trim());
        entity.setDept(nvl(req.getDept(), entity.getDept()));
        entity.setApplicant(nvl(req.getApplicant(), entity.getApplicant()));
        entity.setDate(req.getDate() == null ? entity.getDate() : req.getDate());
        entity.setNeedDate(req.getNeedDate());
        // 归属组织：已有值保持不变（编辑人不等于创建人时不漂移）；历史空值才按当前登录人部门补齐
        if (!StringUtils.hasText(entity.getOrgCode())) {
            entity.setOrgCode(orgCodeForSave(myProfile(), req.getOrgCode()));
        }
        if (req.getFileIds() != null) {
            entity.setFileIds(ContractAttachments.join(req.getFileIds()));
        }
        entity.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(entity);
        if (req.getItems() != null) {
            itemMapper.delete(new LambdaQueryWrapper<ContractPurchasePlanItem>()
                    .eq(ContractPurchasePlanItem::getPlanNo, entity.getNo()));
            for (ContractRequests.PurchasePlanItemSaveRequest itemReq : req.getItems()) {
                insertItem(entity, itemReq);
            }
        }
    }

    public void submit(Long id) {
        ContractPurchasePlan entity = require(id);
        if (!"DRAFT".equals(entity.getStatus()) && !REJECTED.equals(entity.getStatus())) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID);
        }
        String before = entity.getStatus();
        entity.setStatus(PENDING);
        entity.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(entity);
        // 先落库再发起：终审可能同步回调，避免回调读到未提交行；失败退回原状态，避免卡 PENDING 不可重试
        try {
            approvalLauncher.launch(() -> buildApprovalStart(entity));
        } catch (RuntimeException e) {
            mapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ContractPurchasePlan>()
                    .eq(ContractPurchasePlan::getId, entity.getId())
                    .eq(ContractPurchasePlan::getStatus, PENDING)
                    .set(ContractPurchasePlan::getStatus, before));
            entity.setStatus(before);
            throw e;
        }
    }

    /** 构造采购计划审批发起请求；dept 用需求部门（审批模板按部门名解析负责人） */
    private ApprovalStartRequest buildApprovalStart(ContractPurchasePlan entity) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(BIZ_PLAN);
        dto.setBizId(String.valueOf(entity.getId()));
        dto.setBizNo(entity.getNo());
        Long applicantId = AccountContext.getAccountId();
        if (applicantId == null) {
            throw new BizException(ContractErrorCode.APPROVAL_START_FAILED, "无法获取当前登录人，请重新登录后再发起审批");
        }
        dto.setApplicantId(applicantId);
        dto.setApplicantName(AccountContext.getUsername());
        dto.setTitle("采购计划 " + entity.getNo() + " " + nvl(entity.getTitle(), "") + " "
                + (entity.getAmount() == null ? 0 : entity.getAmount()) + " 元");
        dto.setBizIdKind("DOC");
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("planId", String.valueOf(entity.getId()));
        form.put("planNo", entity.getNo());
        form.put("title", entity.getTitle());
        form.put("dept", nvl(entity.getDept(), entity.getOrgCode()));
        form.put("applicant", entity.getApplicant());
        form.put("amount", entity.getAmount());
        form.put("needDate", entity.getNeedDate() == null ? "" : entity.getNeedDate().toString());
        dto.setFormData(form);
        dto.setCallbackUrl(internalBaseUrl + "/internal/contract/approval-callback");
        return dto;
    }

    /** 审批通过：仅存量无实例单据可用（DRAFT / PENDING → APPROVED），在途审批禁止手工绕过 */
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id) {
        ContractPurchasePlan entity = require(id);
        if (!"DRAFT".equals(entity.getStatus()) && !PENDING.equals(entity.getStatus())) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID);
        }
        if (approvalInfoSupport.hasRunning(String.valueOf(id), BIZ_PLAN)) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID,
                    "该计划正在审批中心审批中，请等待审批结果，不能手工通过");
        }
        entity.setStatus(APPROVED);
        entity.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id) {
        ContractPurchasePlan entity = require(id);
        if (!PENDING.equals(entity.getStatus())) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID);
        }
        if (approvalInfoSupport.hasRunning(String.valueOf(id), BIZ_PLAN)) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID,
                    "该计划正在审批中心审批中，请等待审批结果，不能手工驳回");
        }
        entity.setStatus(REJECTED);
        entity.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(entity);
    }

    /**
     * 审批中心终审回调：通过 PENDING→APPROVED，撤回(result=3)→DRAFT（可重新编辑提交），
     * 驳回/终止 PENDING→REJECTED。与财务报销口径一致。
     * internal 调用无登录上下文，不套 dataScope；仅 PENDING 更新，重复投递返回 false。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean handleApprovalResult(String bizId, Boolean approved, Integer result) {
        Long id;
        try {
            id = Long.valueOf(bizId);
        } catch (NumberFormatException e) {
            log.warn("采购计划审批回调 bizId 非数字：{}", bizId);
            return false;
        }
        ContractPurchasePlan entity = mapper.selectById(id);
        if (entity == null || !PENDING.equals(entity.getStatus())) {
            log.info("采购计划审批回调忽略：id={} status={}", id,
                    entity == null ? "deleted" : entity.getStatus());
            return false;
        }
        boolean pass = Boolean.TRUE.equals(approved) || Integer.valueOf(1).equals(result);
        boolean withdrawn = Integer.valueOf(3).equals(result);
        return mapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ContractPurchasePlan>()
                .eq(ContractPurchasePlan::getId, id)
                .eq(ContractPurchasePlan::getStatus, PENDING)
                .set(ContractPurchasePlan::getStatus, pass ? APPROVED : (withdrawn ? DRAFT : REJECTED))) > 0;
    }

    @Override
    public ContractVOs.ApprovalInfoVO approvalInfo(Long id) {
        require(id); // 复用数据权限校验
        return approvalInfoSupport.toVO(approvalInfoSupport.latest(String.valueOf(id), BIZ_PLAN));
    }

    @Transactional(rollbackFor = Exception.class)
    public ContractVOs.ContractVO convert(Long id, ContractRequests.PlanConvertRequest req) {
        ContractPurchasePlan plan = require(id);
        if (!APPROVED.equals(plan.getStatus())) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID, "仅已批准采购计划可转合同");
        }
        if (req == null || req.getPartnerCode() == null || req.getPartnerCode().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "转换时必须指定往来单位");
        }
        List<ContractPurchasePlanItem> planItems = itemsOf(plan.getNo());
        if (planItems.isEmpty()) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID, "采购计划没有明细，不能转合同");
        }
        if (req.getNote() != null && req.getNote().length() > 200) {
            throw new BizException(ErrorCode.PARAM_ERROR, "备注最多 200 字");
        }
        String orgCode = nvl(req.getOrgCode(), plan.getOrgCode());
        // 计划数据兜底：主信息与附件以用户在转合同抽屉填写为准，未填则沿用采购计划
        String fileIds = req.getFileIds() == null || req.getFileIds().isEmpty()
                ? plan.getFileIds() : ContractAttachments.join(req.getFileIds());
        ContractHeader header = contractService.createForPlan(
                ContractServiceImpl.PURCHASE, nvl(req.getName(), plan.getTitle()), req.getPartnerCode().trim(),
                req.getProjectNo() == null ? null : req.getProjectNo().trim(),
                nvl(req.getDept(), plan.getDept()), nvl(req.getOwner(), plan.getApplicant()),
                nvl(req.getPaymentTerms(), ""), nvl(req.getSubject(), ""),
                orgCode, fileIds, plan.getNo(),
                req.getSignedDate(), req.getEffectiveDate(), req.getEndDate(), nvl(req.getNote(), ""));
        for (ContractPurchasePlanItem source : planItems) {
            ContractRequests.ItemSaveRequest itemReq = new ContractRequests.ItemSaveRequest();
            itemReq.setMaterialCode(source.getMaterialCode());
            itemReq.setMaterialName(source.getMaterialName());
            itemReq.setSpec(source.getSpec());
            itemReq.setUnit(source.getUnit());
            itemReq.setQty(source.getQty());
            itemReq.setPrice(source.getPrice());
            itemReq.setAmount(source.getAmount());
            itemReq.setRemark("由采购计划 " + plan.getNo() + " 转入");
            itemService.save(header.getNo(), itemReq);
        }
        plan.setStatus(CONVERTED);
        plan.setContractNo(header.getNo());
        plan.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(plan);
        log.info("采购计划转合同：planNo={} contractNo={}", plan.getNo(), header.getNo());
        return contractService.detail(header.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        ContractPurchasePlan entity = require(id);
        if (!canDelete(entity)) {
            throw new BizException(ContractErrorCode.PLAN_STATUS_INVALID, "仅草稿或已驳回的采购计划可由制单人删除");
        }
        itemMapper.delete(new LambdaQueryWrapper<ContractPurchasePlanItem>()
                .eq(ContractPurchasePlanItem::getPlanNo, entity.getNo()));
        mapper.deleteById(id);
        todoSupport.deleted(ContractTodoSupport.BIZ_PLAN, entity.getId());
    }

    /**
     * 是否允许当前登录人删除：状态 ∈ {草稿 DRAFT, 已驳回 REJECTED} 且是制单人。
     * 驳回态一定发起过审批，按审批实例 applicant_id（账号 ID）精确判定；
     * 草稿态未发起审批，沿用数据范围内可删的既有能力。
     */
    private boolean canDelete(ContractPurchasePlan e) {
        String st = e.getStatus();
        if (!"DRAFT".equals(st) && !"REJECTED".equals(st)) {
            return false;
        }
        if (!"REJECTED".equals(st)) {
            return true;
        }
        Long current = com.laimengchao.sso.utils.AccountContext.getAccountId();
        if (current == null) {
            return false;
        }
        var found = approvalInfoSupport.latest(String.valueOf(e.getId()), BIZ_PLAN);
        return found != null && current.equals(found.getApplicantId());
    }

    private void insertItem(ContractPurchasePlan plan, ContractRequests.PurchasePlanItemSaveRequest req) {
        if (req == null || req.getMaterialCode() == null || req.getMaterialCode().isBlank()
                || req.getQty() == null || req.getPrice() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "采购计划明细必须填写物料、数量与单价");
        }
        String code = req.getMaterialCode().trim();
        LambdaQueryWrapper<ContractMaterial> materialQw = new LambdaQueryWrapper<ContractMaterial>()
                .eq(ContractMaterial::getCode, code).last(" LIMIT 1");
        dataScopeService.applyOrgScope(materialQw, ContractMaterial::getOrgCode);
        ContractMaterial material = materialMapper.selectOne(materialQw);
        if (material == null) {
            throw new BizException(ContractErrorCode.MATERIAL_NOT_FOUND);
        }
        ContractPurchasePlanItem entity = new ContractPurchasePlanItem();
        entity.setPlanNo(plan.getNo());
        entity.setMaterialCode(code);
        entity.setMaterialName(material.getName());
        entity.setSpec(nvl(req.getSpec(), material.getSpec()));
        entity.setUnit(nvl(req.getUnit(), material.getUnit()));
        entity.setQty(req.getQty());
        entity.setPrice(req.getPrice());
        entity.setAmount(req.getQty().multiply(req.getPrice()));
        entity.setOrgCode(plan.getOrgCode());
        entity.setCreatedAt(LocalDateTime.now());
        itemMapper.insert(entity);
    }

    /**
     * 明细跟随主表归属：调用方（detail / convert / toVO）均已通过 require(id) 或列表 applyOrgScope 校验主表数据权限，
     * 子表不再单独套 applyOrgScope，避免历史空 org_code 明细被过滤掉（详情明细、明细数、计划金额全变 0）。
     */
    private List<ContractPurchasePlanItem> itemsOf(String planNo) {
        LambdaQueryWrapper<ContractPurchasePlanItem> qw = new LambdaQueryWrapper<ContractPurchasePlanItem>()
                .eq(ContractPurchasePlanItem::getPlanNo, planNo)
                .orderByAsc(ContractPurchasePlanItem::getId);
        return itemMapper.selectList(qw);
    }

    /** 列表当前页批量取明细，key=计划单号；子表不重复套数据权限，沿用主表已过滤结果 */
    private Map<String, List<ContractPurchasePlanItem>> itemsOfBatch(List<String> planNos) {
        if (planNos == null || planNos.isEmpty()) {
            return Map.of();
        }
        LambdaQueryWrapper<ContractPurchasePlanItem> qw = new LambdaQueryWrapper<ContractPurchasePlanItem>()
                .in(ContractPurchasePlanItem::getPlanNo, planNos)
                .orderByAsc(ContractPurchasePlanItem::getPlanNo)
                .orderByAsc(ContractPurchasePlanItem::getId);
        return itemMapper.selectList(qw).stream()
                .collect(Collectors.groupingBy(ContractPurchasePlanItem::getPlanNo));
    }

    private ContractVOs.PurchasePlanVO toVO(ContractPurchasePlan e) {
        return toVO(e, itemsOf(e.getNo()));
    }

    private ContractVOs.PurchasePlanVO toVO(ContractPurchasePlan e, List<ContractPurchasePlanItem> items) {
        ContractVOs.PurchasePlanVO vo = new ContractVOs.PurchasePlanVO();
        vo.setId(e.getId());
        vo.setNo(e.getNo());
        vo.setTitle(e.getTitle());
        vo.setDept(e.getDept());
        vo.setApplicant(e.getApplicant());
        vo.setDate(e.getDate() == null ? null : e.getDate().toString());
        vo.setNeedDate(e.getNeedDate() == null ? null : e.getNeedDate().toString());
        vo.setStatus(e.getStatus());
        vo.setContractNo(e.getContractNo());
        vo.setOrgCode(e.getOrgCode());
        vo.setCanDelete(canDelete(e));
        BigDecimal amount = items.stream().map(i -> i.getAmount() == null ? BigDecimal.ZERO : i.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        vo.setAmount(amount);
        vo.setItemCount(items.size());
        vo.setItems(new ArrayList<>(items.stream().map(this::toItemVO).toList()));
        List<String> fileIds = ContractAttachments.split(e.getFileIds());
        vo.setFileIds(fileIds);
        vo.setAttachmentUrls(ContractAttachments.signedUrls(fileIds, fileApi));
        return vo;
    }

    private ContractVOs.PurchasePlanItemVO toItemVO(ContractPurchasePlanItem e) {
        ContractVOs.PurchasePlanItemVO vo = new ContractVOs.PurchasePlanItemVO();
        vo.setId(e.getId());
        vo.setPlanNo(e.getPlanNo());
        vo.setMaterialCode(e.getMaterialCode());
        vo.setMaterialName(e.getMaterialName());
        vo.setSpec(e.getSpec());
        vo.setUnit(e.getUnit());
        vo.setQty(e.getQty());
        vo.setPrice(e.getPrice());
        vo.setAmount(e.getAmount());
        return vo;
    }

    /**
     * 采购计划归属组织落库口径：当前登录人所在部门编码（服务端 EHR 反查）优先，
     * 其次前端传值，最后退回账号数据范围根；必须落非空，否则列表会被 applyOrgScope 过滤成空集。
     */
    private String orgCodeForSave(ContractVOs.PurchasePlanProfileVO profile, String requested) {
        if (StringUtils.hasText(profile.getOrgCode())) {
            return profile.getOrgCode();
        }
        if (StringUtils.hasText(requested)) {
            return requested.trim();
        }
        return nvl(dataScopeService.currentScopeCode(), "");
    }

    private String nvl(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
