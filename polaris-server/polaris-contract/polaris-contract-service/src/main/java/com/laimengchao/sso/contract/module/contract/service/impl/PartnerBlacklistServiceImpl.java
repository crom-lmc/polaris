package com.laimengchao.sso.contract.module.contract.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.contract.common.BizNoService;
import com.laimengchao.sso.contract.common.ContractErrorCode;
import com.laimengchao.sso.contract.common.impl.BizNoServiceImpl;
import com.laimengchao.sso.contract.module.contract.dto.ContractRequests;
import com.laimengchao.sso.contract.module.contract.entity.ContractHeader;
import com.laimengchao.sso.contract.module.contract.entity.ContractPartner;
import com.laimengchao.sso.contract.module.contract.entity.ContractPartnerBlacklist;
import com.laimengchao.sso.contract.module.contract.mapper.ContractHeaderMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractPartnerBlacklistMapper;
import com.laimengchao.sso.contract.module.contract.mapper.ContractPartnerMapper;
import com.laimengchao.sso.contract.module.contract.service.PartnerBlacklistService;
import com.laimengchao.sso.contract.module.contract.support.ContractApprovalInfoSupport;
import com.laimengchao.sso.contract.module.contract.support.ContractApprovalLauncher;
import com.laimengchao.sso.contract.module.contract.support.ContractAttachments;
import com.laimengchao.sso.contract.module.contract.vo.ContractVOs;
import com.laimengchao.sso.contract.security.DataScopeService;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 供应商黑名单：移入/移出都是独立审批单据，状态只能由审批回调推进。
 * <p>
 * 生效边界：只有 ACTIVE 参与「新合同引用」拦截；已生效/执行中合同及其后续收付款、应收应付、
 * 验收、凭证均不回溯校验，避免拉黑破坏存量业务链。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PartnerBlacklistServiceImpl implements PartnerBlacklistService {

    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String ACTIVE = "ACTIVE";
    public static final String REJECTED = "REJECTED";
    public static final String RELEASING = "RELEASING";
    public static final String RELEASED = "RELEASED";

    /** 移入审批 */
    public static final String BIZ_BLACKLIST = "contract.partner.blacklist";
    /** 移出审批 */
    public static final String BIZ_BLACKLIST_RELEASE = "contract.partner.blacklist.release";

    private static final List<String> EFFECTIVE_CONTRACT_STATUS = List.of("EFFECTIVE", "EXECUTING");
    /** 审批在途状态：无论日期是否已过都阻断重复申请 */
    private static final List<String> IN_FLIGHT_STATUS = List.of(PENDING, RELEASING);

    private final ContractPartnerBlacklistMapper mapper;
    private final ContractPartnerMapper partnerMapper;
    private final ContractHeaderMapper headerMapper;
    private final BizNoService bizNoService;
    private final DataScopeService dataScopeService;
    private final ContractApprovalLauncher approvalLauncher;
    private final ContractApprovalInfoSupport approvalInfoSupport;
    private final FileApi fileApi;

    @Value("${contract.internal-base-url:http://127.0.0.1:9015}")
    private String internalBaseUrl;

    @Override
    public PageResult<ContractVOs.PartnerBlacklistVO> page(String keyword, String partnerCode, String status,
                                                           Boolean permanent, LocalDate from, LocalDate to,
                                                           int page, int size) {
        LambdaQueryWrapper<ContractPartnerBlacklist> qw = new LambdaQueryWrapper<ContractPartnerBlacklist>()
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(ContractPartnerBlacklist::getPartnerCode, trim(keyword))
                        .or().like(ContractPartnerBlacklist::getPartnerName, trim(keyword))
                        .or().like(ContractPartnerBlacklist::getNo, trim(keyword)))
                .eq(partnerCode != null && !partnerCode.isBlank(), ContractPartnerBlacklist::getPartnerCode, trim(partnerCode))
                .eq(status != null && !status.isBlank(), ContractPartnerBlacklist::getStatus, trim(status))
                .eq(permanent != null, ContractPartnerBlacklist::getPermanent, permanent)
                .ge(from != null, ContractPartnerBlacklist::getCreatedAt, from == null ? null : from.atStartOfDay())
                .lt(to != null, ContractPartnerBlacklist::getCreatedAt, to == null ? null : to.plusDays(1).atStartOfDay())
                .orderByDesc(ContractPartnerBlacklist::getCreatedAt)
                .orderByDesc(ContractPartnerBlacklist::getId);
        dataScopeService.applyOrgScope(qw, ContractPartnerBlacklist::getOrgCode);
        Page<ContractPartnerBlacklist> p = mapper.selectPage(new Page<>(Math.max(page, 1), Math.max(size, 1)), qw);
        // 当前页供应商的有效合同数一次批量统计，避免每行一次 COUNT
        Map<String, Integer> counts = activeContractCounts(p.getRecords().stream()
                .map(ContractPartnerBlacklist::getPartnerCode).collect(Collectors.toSet()));
        return PageResult.of(p.getRecords().stream()
                        .map(e -> toVO(e, counts.getOrDefault(e.getPartnerCode(), 0)))
                        .toList(),
                p.getTotal(), p.getCurrent(), p.getSize());
    }

    @Override
    public ContractVOs.PartnerBlacklistVO detail(Long id) {
        return toVO(require(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ContractVOs.PartnerBlacklistVO save(ContractRequests.PartnerBlacklistSaveRequest req) {
        if (req == null || !hasText(req.getPartnerCode()) || !hasText(req.getReason())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "供应商与拉黑原因为必填");
        }
        ContractPartner partner = requireSupplier(req.getPartnerCode());
        validateDates(req.getPermanent(), req.getStartDate(), req.getEndDate());
        ensureNoDuplicate(partner.getCode(), null);
        String orgCode = nvl(req.getOrgCode(), partner.getOrgCode());
        if (orgCode.isBlank()) {
            orgCode = nvl(dataScopeService.currentScopeCode(), "");
        }
        if (orgCode.isBlank()) {
            throw new BizException(ContractErrorCode.ORG_REQUIRED);
        }
        ContractPartnerBlacklist e = new ContractPartnerBlacklist();
        apply(e, req, partner, orgCode);
        e.setNo(bizNoService.next(BizNoServiceImpl.TABLE_PARTNER_BLACKLIST));
        e.setStatus(DRAFT);
        e.setApplicantId(AccountContext.getAccountId());
        e.setApplicantName(nvl(AccountContext.getUsername(), ""));
        e.setFileIds(ContractAttachments.join(req.getFileIds()));
        e.setCreatedAt(LocalDateTime.now());
        mapper.insert(e);
        return toVO(e);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ContractRequests.PartnerBlacklistSaveRequest req) {
        ContractPartnerBlacklist e = require(id);
        if (!DRAFT.equals(e.getStatus()) && !REJECTED.equals(e.getStatus())) {
            throw new BizException(ContractErrorCode.BLACKLIST_STATUS_INVALID, "仅草稿/驳回的黑名单申请可编辑");
        }
        if (req == null || !hasText(req.getPartnerCode()) || !hasText(req.getReason())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "供应商与拉黑原因为必填");
        }
        ContractPartner partner = requireSupplier(req.getPartnerCode());
        validateDates(req.getPermanent(), req.getStartDate(), req.getEndDate());
        ensureNoDuplicate(partner.getCode(), e.getId());
        String orgCode = nvl(req.getOrgCode(), partner.getOrgCode());
        if (orgCode.isBlank()) {
            orgCode = nvl(e.getOrgCode(), "");
        }
        if (orgCode.isBlank()) {
            throw new BizException(ContractErrorCode.ORG_REQUIRED);
        }
        apply(e, req, partner, orgCode);
        if (req.getFileIds() != null) {
            e.setFileIds(ContractAttachments.join(req.getFileIds()));
        }
        e.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(e);
    }

    @Override
    public void submit(Long id) {
        ContractPartnerBlacklist e = require(id);
        if (!DRAFT.equals(e.getStatus()) && !REJECTED.equals(e.getStatus())) {
            throw new BizException(ContractErrorCode.BLACKLIST_STATUS_INVALID, "仅草稿/驳回的黑名单申请可提交审批");
        }
        if (!hasText(e.getOrgCode())) {
            throw new BizException(ContractErrorCode.ORG_REQUIRED, "黑名单缺归属组织，无法解析审批人");
        }
        validateDates(e.getPermanent(), e.getStartDate(), e.getEndDate());
        ensureNoDuplicate(e.getPartnerCode(), e.getId());
        String before = e.getStatus();
        e.setStatus(PENDING);
        e.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(e);
        // 先落库再发起审批，避免同步回调读不到最新状态；失败退回原状态避免卡在 PENDING
        try {
            approvalLauncher.launch(() -> buildApprovalStart(e, false));
        } catch (RuntimeException ex) {
            rollbackStatus(e.getId(), PENDING, before);
            throw ex;
        }
    }

    @Override
    public void requestRelease(Long id, ContractRequests.PartnerBlacklistReleaseRequest req) {
        ContractPartnerBlacklist e = require(id);
        if (!ACTIVE.equals(e.getStatus())) {
            throw new BizException(ContractErrorCode.BLACKLIST_STATUS_INVALID, "仅生效中的黑名单可申请移出");
        }
        if (approvalInfoSupport.hasRunning(String.valueOf(e.getId()), BIZ_BLACKLIST, BIZ_BLACKLIST_RELEASE)) {
            throw new BizException(ContractErrorCode.BLACKLIST_STATUS_INVALID, "该黑名单已有在途审批，请勿重复提交");
        }
        String reason = req == null ? "" : trim(req.getReason());
        e.setStatus(RELEASING);
        e.setReleaseReason(reason);
        e.setReleaseApplicantId(AccountContext.getAccountId());
        e.setReleaseApplicantName(nvl(AccountContext.getUsername(), ""));
        e.setUpdatedAt(LocalDateTime.now());
        mapper.updateById(e);
        try {
            approvalLauncher.launch(() -> buildApprovalStart(e, true));
        } catch (RuntimeException ex) {
            mapper.update(null, new LambdaUpdateWrapper<ContractPartnerBlacklist>()
                    .eq(ContractPartnerBlacklist::getId, e.getId())
                    .eq(ContractPartnerBlacklist::getStatus, RELEASING)
                    .set(ContractPartnerBlacklist::getStatus, ACTIVE)
                    .set(ContractPartnerBlacklist::getReleaseReason, "")
                    .set(ContractPartnerBlacklist::getReleaseApplicantId, null)
                    .set(ContractPartnerBlacklist::getReleaseApplicantName, ""));
            e.setStatus(ACTIVE);
            throw ex;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean handleApprovalResult(String bizId, Boolean approved, Integer result) {
        Long id = parseId(bizId);
        if (id == null) {
            return false;
        }
        ContractPartnerBlacklist e = mapper.selectById(id);
        if (e == null || !PENDING.equals(e.getStatus())) {
            log.info("黑名单移入审批回调忽略：id={} status={}", id, e == null ? "deleted" : e.getStatus());
            return false;
        }
        boolean pass = Boolean.TRUE.equals(approved) || Integer.valueOf(1).equals(result);
        boolean withdrawn = Integer.valueOf(3).equals(result);
        // 审批流转期间结束日期可能已过，通过时直接归档，避免回写 ACTIVE 后列表又显示"生效中"
        boolean expired = e.getEndDate() != null && e.getEndDate().isBefore(LocalDate.now());
        String target = pass ? (expired ? RELEASED : ACTIVE) : (withdrawn ? DRAFT : REJECTED);
        LambdaUpdateWrapper<ContractPartnerBlacklist> uw = new LambdaUpdateWrapper<ContractPartnerBlacklist>()
                .eq(ContractPartnerBlacklist::getId, id)
                .eq(ContractPartnerBlacklist::getStatus, PENDING)
                .set(ContractPartnerBlacklist::getStatus, target)
                .set(ContractPartnerBlacklist::getUpdatedAt, LocalDateTime.now());
        if (pass && expired) {
            uw.set(ContractPartnerBlacklist::getReleaseReason, "期限届满自动解除")
                    .set(ContractPartnerBlacklist::getReleasedAt, LocalDateTime.now());
        }
        return mapper.update(null, uw) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean handleReleaseApprovalResult(String bizId, Boolean approved, Integer result) {
        Long id = parseId(bizId);
        if (id == null) {
            return false;
        }
        ContractPartnerBlacklist e = mapper.selectById(id);
        if (e == null || !RELEASING.equals(e.getStatus())) {
            log.info("黑名单移出审批回调忽略：id={} status={}", id, e == null ? "deleted" : e.getStatus());
            return false;
        }
        boolean pass = Boolean.TRUE.equals(approved) || Integer.valueOf(1).equals(result);
        LambdaUpdateWrapper<ContractPartnerBlacklist> uw = new LambdaUpdateWrapper<ContractPartnerBlacklist>()
                .eq(ContractPartnerBlacklist::getId, id)
                .eq(ContractPartnerBlacklist::getStatus, RELEASING);
        if (pass) {
            uw.set(ContractPartnerBlacklist::getStatus, RELEASED)
                    .set(ContractPartnerBlacklist::getReleasedAt, LocalDateTime.now());
        } else {
            uw.set(ContractPartnerBlacklist::getStatus, ACTIVE)
                    .set(ContractPartnerBlacklist::getReleasedAt, null)
                    .set(ContractPartnerBlacklist::getReleaseReason, "")
                    .set(ContractPartnerBlacklist::getReleaseApplicantId, null)
                    .set(ContractPartnerBlacklist::getReleaseApplicantName, "");
        }
        uw.set(ContractPartnerBlacklist::getUpdatedAt, LocalDateTime.now());
        return mapper.update(null, uw) > 0;
    }

    @Override
    public ContractVOs.ApprovalInfoVO approvalInfo(Long id) {
        require(id); // 复用数据权限校验
        return approvalInfoSupport.toVO(approvalInfoSupport.latest(
                String.valueOf(id), BIZ_BLACKLIST, BIZ_BLACKLIST_RELEASE));
    }

    @Override
    public void assertNotBlacklisted(String partnerCode, LocalDate bizDate) {
        String code = trim(partnerCode);
        if (code.isEmpty()) {
            return;
        }
        LocalDate date = bizDate == null ? LocalDate.now() : bizDate;
        Long count = mapper.selectCount(new LambdaQueryWrapper<ContractPartnerBlacklist>()
                .eq(ContractPartnerBlacklist::getPartnerCode, code)
                .eq(ContractPartnerBlacklist::getStatus, ACTIVE)
                .and(w -> w.eq(ContractPartnerBlacklist::getPermanent, Boolean.TRUE)
                        .or(n -> n.le(ContractPartnerBlacklist::getStartDate, date)
                                .ge(ContractPartnerBlacklist::getEndDate, date))));
        if (count != null && count > 0) {
            throw new BizException(ContractErrorCode.PARTNER_BLACKLISTED,
                    "供应商 " + code + " 已被列入黑名单，不能关联新合同；执行中合同及其下游单据不受影响");
        }
    }

    @Override
    public List<String> activePartnerCodes() {
        LambdaQueryWrapper<ContractPartnerBlacklist> qw = new LambdaQueryWrapper<ContractPartnerBlacklist>()
                .eq(ContractPartnerBlacklist::getStatus, ACTIVE)
                .and(w -> w.eq(ContractPartnerBlacklist::getPermanent, Boolean.TRUE)
                        .or(n -> n.le(ContractPartnerBlacklist::getStartDate, LocalDate.now())
                                .ge(ContractPartnerBlacklist::getEndDate, LocalDate.now())));
        dataScopeService.applyOrgScope(qw, ContractPartnerBlacklist::getOrgCode);
        return mapper.selectList(qw).stream()
                .map(ContractPartnerBlacklist::getPartnerCode)
                .filter(c -> c != null && !c.isBlank())
                .distinct()
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int expireByDate() {
        LocalDateTime now = LocalDateTime.now();
        // permanent=true 时 apply() 会把 end_date 置空，因此只靠 end_date 判断即可覆盖全部按日期拉黑记录
        return mapper.update(null, new LambdaUpdateWrapper<ContractPartnerBlacklist>()
                .eq(ContractPartnerBlacklist::getStatus, ACTIVE)
                .isNotNull(ContractPartnerBlacklist::getEndDate)
                .lt(ContractPartnerBlacklist::getEndDate, now.toLocalDate())
                .set(ContractPartnerBlacklist::getStatus, RELEASED)
                .set(ContractPartnerBlacklist::getReleaseReason, "期限届满自动解除")
                .set(ContractPartnerBlacklist::getReleasedAt, now)
                .set(ContractPartnerBlacklist::getUpdatedAt, now));
    }

    /** 构造审批发起请求：移入/移出分 bizType，applicantId 必填（settings 表非空无默认值） */
    private ApprovalStartRequest buildApprovalStart(ContractPartnerBlacklist e, boolean release) {
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(release ? BIZ_BLACKLIST_RELEASE : BIZ_BLACKLIST);
        dto.setBizId(String.valueOf(e.getId()));
        dto.setBizNo(release ? e.getNo() + "-SC" : e.getNo());
        dto.setSubjectId(String.valueOf(e.getId()));
        dto.setBizIdKind("DOC");
        Long applicantId = AccountContext.getAccountId();
        if (applicantId == null) {
            throw new BizException(ContractErrorCode.APPROVAL_START_FAILED, "无法获取当前登录人，请重新登录后再发起审批");
        }
        dto.setApplicantId(applicantId);
        dto.setApplicantName(nvl(AccountContext.getUsername(), ""));
        dto.setTitle((release ? "供应商黑名单移出 " : "供应商黑名单移入 ")
                + e.getNo() + " " + e.getPartnerName());
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("blacklistId", String.valueOf(e.getId()));
        form.put("no", e.getNo());
        form.put("partnerCode", e.getPartnerCode());
        form.put("partnerName", e.getPartnerName());
        form.put("reason", e.getReason());
        form.put("permanent", Boolean.TRUE.equals(e.getPermanent()) ? "永久" : "按日期");
        form.put("startDate", e.getStartDate() == null ? "" : e.getStartDate().toString());
        form.put("endDate", e.getEndDate() == null ? "永久" : e.getEndDate().toString());
        form.put("dept", e.getOrgCode());
        form.put("applicant", release ? e.getReleaseApplicantName() : e.getApplicantName());
        form.put("fileIds", ContractAttachments.join(ContractAttachments.split(e.getFileIds())));
        form.put("activeContractCount", activeContractCount(e.getPartnerCode()));
        if (release) {
            form.put("releaseReason", e.getReleaseReason());
        }
        dto.setFormData(form);
        dto.setCallbackUrl(internalBaseUrl + "/internal/contract/approval-callback");
        return dto;
    }

    private int activeContractCount(String partnerCode) {
        if (!hasText(partnerCode)) {
            return 0;
        }
        LambdaQueryWrapper<ContractHeader> qw = new LambdaQueryWrapper<ContractHeader>()
                .eq(ContractHeader::getPartnerCode, trim(partnerCode))
                .in(ContractHeader::getStatus, EFFECTIVE_CONTRACT_STATUS);
        dataScopeService.applyOrgScope(qw, ContractHeader::getOrgCode);
        Long count = headerMapper.selectCount(qw);
        return count == null ? 0 : count.intValue();
    }

    /** 当前页黑名单供应商的有效合同数批量汇总，key=供应商编码 */
    private Map<String, Integer> activeContractCounts(Set<String> partnerCodes) {
        if (partnerCodes == null || partnerCodes.isEmpty()) {
            return Map.of();
        }
        LambdaQueryWrapper<ContractHeader> qw = new LambdaQueryWrapper<ContractHeader>()
                .select(ContractHeader::getPartnerCode)
                .in(ContractHeader::getPartnerCode, partnerCodes)
                .in(ContractHeader::getStatus, EFFECTIVE_CONTRACT_STATUS);
        dataScopeService.applyOrgScope(qw, ContractHeader::getOrgCode);
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ContractHeader h : headerMapper.selectList(qw)) {
            counts.merge(h.getPartnerCode(), 1, Integer::sum);
        }
        return counts;
    }

    private ContractPartnerBlacklist require(Long id) {
        ContractPartnerBlacklist e = id == null ? null : mapper.selectById(id);
        if (e == null) {
            throw new BizException(ContractErrorCode.BLACKLIST_NOT_FOUND);
        }
        dataScopeService.assertCanAccessOrg(e.getOrgCode());
        return e;
    }

    private ContractPartner requireSupplier(String partnerCode) {
        LambdaQueryWrapper<ContractPartner> qw = new LambdaQueryWrapper<ContractPartner>()
                .eq(ContractPartner::getCode, trim(partnerCode)).last(" LIMIT 1");
        dataScopeService.applyOrgScope(qw, ContractPartner::getOrgCode);
        ContractPartner partner = partnerMapper.selectOne(qw);
        if (partner == null) {
            throw new BizException(ContractErrorCode.PARTNER_NOT_FOUND);
        }
        String role = nvl(partner.getRole(), "");
        if (!"SUPPLIER".equals(role) && !"BOTH".equals(role)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "黑名单只支持供应商或兼具供应商角色的往来单位");
        }
        return partner;
    }

    private void ensureNoDuplicate(String partnerCode, Long excludeId) {
        LocalDate today = LocalDate.now();
        Long count = mapper.selectCount(new LambdaQueryWrapper<ContractPartnerBlacklist>()
                .eq(ContractPartnerBlacklist::getPartnerCode, trim(partnerCode))
                .and(w -> w.in(ContractPartnerBlacklist::getStatus, IN_FLIGHT_STATUS)
                        .or(n -> n.eq(ContractPartnerBlacklist::getStatus, ACTIVE)
                                // 永久（end_date 为空）或未到结束日才算占用；已过期的 ACTIVE 允许重新拉黑
                                .and(m -> m.isNull(ContractPartnerBlacklist::getEndDate)
                                        .or(o -> o.ge(ContractPartnerBlacklist::getEndDate, today)))))
                .ne(excludeId != null, ContractPartnerBlacklist::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException(ContractErrorCode.BLACKLIST_EXISTS);
        }
    }

    private static void validateDates(Boolean permanent, LocalDate startDate, LocalDate endDate) {
        if (Boolean.TRUE.equals(permanent)) {
            return;
        }
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new BizException(ContractErrorCode.BLACKLIST_DATE_INVALID);
        }
    }

    private void apply(ContractPartnerBlacklist e, ContractRequests.PartnerBlacklistSaveRequest req,
                       ContractPartner partner, String orgCode) {
        boolean permanent = Boolean.TRUE.equals(req.getPermanent());
        e.setPartnerCode(partner.getCode());
        e.setPartnerName(partner.getName());
        e.setReason(trim(req.getReason()));
        e.setPermanent(permanent);
        e.setStartDate(permanent ? null : req.getStartDate());
        e.setEndDate(permanent ? null : req.getEndDate());
        e.setOrgCode(orgCode);
        e.setDept(nvl(req.getDept(), orgCode));
    }

    private void rollbackStatus(Long id, String from, String to) {
        mapper.update(null, new LambdaUpdateWrapper<ContractPartnerBlacklist>()
                .eq(ContractPartnerBlacklist::getId, id)
                .eq(ContractPartnerBlacklist::getStatus, from)
                .set(ContractPartnerBlacklist::getStatus, to));
    }

    private static Long parseId(String bizId) {
        try {
            return bizId == null ? null : Long.valueOf(bizId);
        } catch (NumberFormatException e) {
            log.warn("黑名单审批回调 bizId 非数字：{}", bizId);
            return null;
        }
    }

    private ContractVOs.PartnerBlacklistVO toVO(ContractPartnerBlacklist e) {
        return toVO(e, activeContractCount(e.getPartnerCode()));
    }

    private ContractVOs.PartnerBlacklistVO toVO(ContractPartnerBlacklist e, int activeContractCount) {
        ContractVOs.PartnerBlacklistVO vo = new ContractVOs.PartnerBlacklistVO();
        vo.setId(e.getId());
        vo.setNo(e.getNo());
        vo.setPartnerCode(e.getPartnerCode());
        vo.setPartnerName(e.getPartnerName());
        vo.setReason(e.getReason());
        vo.setPermanent(Boolean.TRUE.equals(e.getPermanent()));
        vo.setStartDate(e.getStartDate() == null ? null : e.getStartDate().toString());
        vo.setEndDate(e.getEndDate() == null ? null : e.getEndDate().toString());
        vo.setStatus(e.getStatus());
        vo.setDept(e.getDept());
        vo.setOrgCode(e.getOrgCode());
        vo.setApplicantName(e.getApplicantName());
        vo.setReleaseReason(e.getReleaseReason());
        vo.setReleasedAt(e.getReleasedAt() == null ? null : e.getReleasedAt().toString());
        vo.setCreatedAt(e.getCreatedAt() == null ? null : e.getCreatedAt().toString());
        List<String> fileIds = ContractAttachments.split(e.getFileIds());
        vo.setFileIds(fileIds);
        vo.setAttachmentUrls(ContractAttachments.signedUrls(fileIds, fileApi));
        vo.setActiveContractCount(activeContractCount);
        return vo;
    }

    private static boolean hasText(String v) {
        return v != null && !v.isBlank();
    }

    private static String nvl(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
