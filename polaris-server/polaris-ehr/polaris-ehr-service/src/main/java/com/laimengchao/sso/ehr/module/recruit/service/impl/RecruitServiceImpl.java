package com.laimengchao.sso.ehr.module.recruit.service.impl;

import com.laimengchao.sso.ehr.module.employee.service.impl.EmployeeServiceImpl;
import com.laimengchao.sso.ehr.module.recruit.service.RecruitService;
import com.laimengchao.sso.ehr.module.recruit.service.InterviewService;
import com.laimengchao.sso.ehr.module.recruit.service.RecruitCommService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.ehr.module.approval.support.ApprovalLauncher;
import com.laimengchao.sso.ehr.module.employee.dto.ApprovalCallbackRequest;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.ehr.module.employee.service.EmployeeService;
import com.laimengchao.sso.ehr.module.org.entity.OrgNode;
import com.laimengchao.sso.ehr.module.org.mapper.OrgNodeMapper;
import com.laimengchao.sso.ehr.security.DataScopeService;
import com.laimengchao.sso.ehr.module.recruit.dto.CandidateRequest;
import com.laimengchao.sso.ehr.module.recruit.dto.OfferRequest;
import com.laimengchao.sso.ehr.module.recruit.entity.Candidate;
import com.laimengchao.sso.ehr.module.recruit.entity.JobPost;
import com.laimengchao.sso.ehr.module.recruit.entity.Offer;
import com.laimengchao.sso.ehr.module.recruit.mapper.CandidateMapper;
import com.laimengchao.sso.ehr.module.recruit.mapper.OfferMapper;
import com.laimengchao.sso.ehr.module.recruit.vo.CandidateVO;
import com.laimengchao.sso.ehr.module.recruit.vo.OfferVO;
import com.laimengchao.sso.common.security.SecurityUser;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.ehr.common.BizNoService;
import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalActionRequest;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 招聘管道：候选人分阶段看板 + 录用 Offer 审批。
 * <p>
 * Offer 提交后走审批中心（薪资不超档位：用人部门 → HR；超档位加总经理终审），
 * 终审通过自动生成一条「待入职」员工草稿，驳回/撤销则候选人退回面试中。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecruitServiceImpl implements RecruitService {

    public static final String STAGE_RESUME = "RESUME";
    public static final String STAGE_INTERVIEW = "INTERVIEW";
    public static final String STAGE_OFFER = "OFFER";
    public static final String STAGE_REJECTED = "REJECTED";

    public static final String STATUS_APPROVING = "APPROVING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_DECLINED = "DECLINED";
    public static final String STATUS_REJECTED = "REJECTED";
    /** 在途/有效 Offer：审批中、待确认、已确认都占用候选人，放弃/驳回不再占用 */
    private static final List<String> ACTIVE_OFFER_STATUSES =
            List.of(STATUS_APPROVING, STATUS_APPROVED, STATUS_CONFIRMED);

    /** 录用审批场景编码，对应 settings 的 cfg_biz_scene.biz_type */
    public static final String BIZ_OFFER = "ehr.recruit.offer";
    public static final String BIZ_OFFER_SENIOR = "ehr.recruit.offer.senior";

    private static final String CALLBACK_PATH = "/internal/ehr/approval-callback";
    private static final Set<String> STAGES = Set.of(STAGE_RESUME, STAGE_INTERVIEW, STAGE_OFFER, STAGE_REJECTED);

    private final CandidateMapper candidateMapper;
    private final OfferMapper offerMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeService employeeService;
    private final OrgNodeMapper orgMapper;
    private final ApprovalLauncher approvalLauncher;
    private final ApprovalApi approvalApi;
    private final com.laimengchao.sso.ehr.module.recruit.mapper.JobPostMapper jobPostMapper;
    private final com.laimengchao.sso.ehr.module.attachment.service.AttachmentService attachmentService;
    private final InterviewService interviewService;
    private final RecruitCommService recruitCommService;
    private final BizNoService bizNoService;
    private final DataScopeService dataScopeService;

    @Value("${ehr.self-base-url:http://127.0.0.1:9006}")
    private String selfBaseUrl;

    /** 薪资档位线：月薪超过该值需要总经理终审 */
    @Value("${ehr.recruit.salary-threshold:20000}")
    private BigDecimal salaryThreshold;

    /* ---------------- 候选人 ---------------- */

    public R.Page<CandidateVO> pageCandidates(String stage, String keyword, LocalDate from, LocalDate to,
                                              int page, int size) {
        LambdaQueryWrapper<Candidate> w = new LambdaQueryWrapper<>();
        if (stage != null && !stage.isBlank()) {
            w.eq(Candidate::getStage, stage);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(Candidate::getName, kw)
                    .or().like(Candidate::getMobile, kw)
                    .or().like(Candidate::getPosition, kw));
        }
        if (from != null) {
            w.ge(Candidate::getCreatedAt, from.atStartOfDay());
        }
        if (to != null) {
            w.lt(Candidate::getCreatedAt, to.plusDays(1).atStartOfDay());
        }
        dataScopeService.applyOrgScope(w, Candidate::getOrgCode);
        w.orderByDesc(Candidate::getCreatedAt);
        IPage<Candidate> p = candidateMapper.selectPage(new Page<>(page, size), w);
        if (p.getRecords().isEmpty()) {
            return R.Page.of(List.of(), 0);
        }
        List<Long> ids = p.getRecords().stream().map(Candidate::getId).toList();
        Map<Long, Offer> offerMap = latestOffers(ids);
        Map<Long, OrgNode> orgMap = orgMap();

        List<Long> empIds = p.getRecords().stream().map(Candidate::getEmployeeId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, Employee> empMap = empIds.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(empIds).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity()));

        List<Long> jobIds = p.getRecords().stream().map(Candidate::getJobId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, String> jobTitles = jobIds.isEmpty() ? Map.of()
                : jobPostMapper.selectBatchIds(jobIds).stream()
                .collect(Collectors.toMap(JobPost::getId, j -> nvl(j.getTitle())));

        // 同手机号在途记录提示：只统计未淘汰的候选人，不自动合并
        List<String> mobiles = p.getRecords().stream().map(Candidate::getMobile)
                .filter(m -> m != null && !m.isBlank()).distinct().toList();
        Map<String, Long> mobileCounts = mobiles.isEmpty() ? Map.of()
                : candidateMapper.selectList(new LambdaQueryWrapper<Candidate>()
                        .in(Candidate::getMobile, mobiles)
                        .ne(Candidate::getStage, STAGE_REJECTED))
                .stream().collect(Collectors.groupingBy(c -> nvl(c.getMobile()), Collectors.counting()));

        Map<Long, InterviewService.Summary> interviewSummaries = interviewService.summaries(ids);
        Map<Long, com.laimengchao.sso.ehr.module.recruit.entity.CandidateComm> commMap =
                recruitCommService.lastCommMap(ids);

        List<CandidateVO> list = p.getRecords().stream()
                .map(c -> {
                    CandidateVO vo = toCandidateVO(c, offerMap.get(c.getId()), orgMap);
                    vo.setJobTitle(c.getJobId() == null ? null : jobTitles.get(c.getJobId()));
                    Employee emp = c.getEmployeeId() == null ? null : empMap.get(c.getEmployeeId());
                    vo.setEmployeeStatus(emp == null || emp.getStatus() == null ? null : String.valueOf(emp.getStatus()));
                    vo.setEmployeeStatusLabel(emp == null ? null : employeeStatusLabel(emp.getStatus()));
                    vo.setAccountOpened(emp != null && emp.getAccountId() != null);
                    long same = mobileCounts.getOrDefault(nvl(c.getMobile()), 1L);
                    vo.setActiveApplyCount((int) Math.max(0, same - 1));
                    InterviewService.Summary iv = interviewSummaries.get(c.getId());
                    if (iv != null) {
                        vo.setInterviewRoundNo(iv.passedRound);
                        vo.setInterviewPendingCount(iv.pendingCount);
                        vo.setInterviewNextAt(iv.nextAt == null ? null : iv.nextAt.toString());
                    } else {
                        vo.setInterviewPendingCount(0);
                    }
                    com.laimengchao.sso.ehr.module.recruit.entity.CandidateComm comm = commMap.get(c.getId());
                    if (comm != null) {
                        vo.setLastCommAt(comm.getOccurredAt() == null ? null : comm.getOccurredAt().toString());
                        vo.setLastCommContent(comm.getContent());
                    }
                    return vo;
                })
                .toList();
        return R.Page.of(list, p.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    public CandidateVO createCandidate(CandidateRequest req) {
        SecurityUser user = currentUser();
        Candidate c = new Candidate();
        c.setCandidateNo(bizNoService.next("ehr_candidate"));
        applyCandidate(c, req, STAGE_RESUME);
        c.setOwnerId(user.getAccountId());
        c.setOwnerName(nvl(user.getUsername()));
        if (c.getOrgId() != null) {
            OrgNode org = orgMapper.selectById(c.getOrgId());
            if (org != null) {
                c.setOrgCode(org.getCode());
            }
        }
        candidateMapper.insert(c);
        return toCandidateVO(c, null, orgMap());
    }

    @Transactional(rollbackFor = Exception.class)
    public CandidateVO updateCandidate(Long id, CandidateRequest req) {
        Candidate c = requireCandidate(id);
        String targetStage = normalizedStage(req.getStage(), c.getStage());
        if (STAGE_REJECTED.equals(targetStage) && hasActiveOffer(id)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该候选人已有审批中/已通过的 Offer，不能淘汰");
        }
        applyCandidate(c, req, targetStage);
        candidateMapper.updateById(c);
        return toCandidateVO(c, activeOffer(id), orgMap());
    }

    public ResumeDownload downloadResume(Long id) {
        Candidate candidate = requireCandidate(id);
        if (candidate.getResumeFileId() == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "候选人未上传简历");
        }
        Resource resource = attachmentService.download(
                candidate.getResumeFileId(), currentUser().getAccountId(), true);
        return new ResumeDownload(resource, attachmentService.fileName(candidate.getResumeFileId()));
    }

    /** 淘汰：有审批中/已通过的 Offer 时不允许 */
    @Transactional(rollbackFor = Exception.class)
    public void eliminate(Long id, String remark) {
        Candidate c = requireCandidate(id);
        if (hasActiveOffer(id)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该候选人已有审批中/已通过的 Offer，请先处理 Offer");
        }
        c.setStage(STAGE_REJECTED);
        if (remark != null && !remark.isBlank()) {
            c.setRemark(remark.trim());
        }
        candidateMapper.updateById(c);
    }

    /** 恢复：已淘汰 → 面试中 */
    @Transactional(rollbackFor = Exception.class)
    public void restore(Long id) {
        Candidate c = requireCandidate(id);
        if (!STAGE_REJECTED.equals(c.getStage())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有已淘汰的候选人可以恢复");
        }
        c.setStage(STAGE_INTERVIEW);
        candidateMapper.updateById(c);
    }

    /* ---------------- Offer ---------------- */

    public R.Page<OfferVO> pageOffers(String status, String keyword, LocalDate from, LocalDate to,
                                      int page, int size) {
        LambdaQueryWrapper<Offer> w = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            w.eq(Offer::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            List<Long> candidateIds = candidateMapper.selectList(new LambdaQueryWrapper<Candidate>()
                            .like(Candidate::getName, kw).or().like(Candidate::getMobile, kw))
                    .stream().map(Candidate::getId).toList();
            if (candidateIds.isEmpty()) {
                return R.Page.of(List.of(), 0);
            }
            w.in(Offer::getCandidateId, candidateIds);
        }
        if (from != null) {
            w.ge(Offer::getCreatedAt, from.atStartOfDay());
        }
        if (to != null) {
            w.lt(Offer::getCreatedAt, to.plusDays(1).atStartOfDay());
        }
        // 一位候选人只展示最近一张 Offer：同一人「撤回/驳回 → 重新提交」历史遗留的重复行不再重复列出
        w.inSql(Offer::getId, "select max(id) from ehr_offer group by candidate_id");
        dataScopeService.applyOrgScope(w, Offer::getOrgCode);
        w.orderByDesc(Offer::getId);
        IPage<Offer> p = offerMapper.selectPage(new Page<>(page, size), w);
        if (p.getRecords().isEmpty()) {
            return R.Page.of(List.of(), 0);
        }
        Map<Long, Candidate> candidates = candidateMapper.selectBatchIds(
                        p.getRecords().stream().map(Offer::getCandidateId).distinct().toList())
                .stream().collect(Collectors.toMap(Candidate::getId, Function.identity()));
        List<Long> empIds = p.getRecords().stream().map(Offer::getEmployeeId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, Employee> employees = empIds.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(empIds).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity()));
        Map<Long, OrgNode> orgMap = orgMap();
        List<OfferVO> list = p.getRecords().stream()
                // employeeId 为空时不能直接 get：employees 可能是 Map.of()（一个都已建档时），不可变 Map 不接受 null key
                .map(o -> toOfferVO(o, candidates.get(o.getCandidateId()),
                        o.getEmployeeId() == null ? null : employees.get(o.getEmployeeId()), orgMap))
                .toList();
        return R.Page.of(list, p.getTotal());
    }

    /**
     * 发起录用审批：本地先落 APPROVING 并提交，再远程发起（三段式避免同步回调读到未提交数据）。
     * 远程发起失败且审批中心确认无在途单时，回滚本地 Offer 并还原候选人阶段。
     */
    public OfferVO createOffer(OfferRequest req) {
        SecurityUser user = currentUser();
        Candidate c = requireCandidate(req.getCandidateId());
        if (STAGE_REJECTED.equals(c.getStage())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "已淘汰的候选人不能发起 Offer");
        }
        if (hasActiveOffer(c.getId())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "该候选人已有审批中/已通过的 Offer");
        }
        if (interviewService.passedRound(c.getId()) == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请先完成面试并通过后再发起 Offer");
        }
        if (interviewService.hasPending(c.getId())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "还有未完成的面试安排，请先完成或取消");
        }
        LocalDate onboardDate = parseDate(req.getExpectedOnboardDate());
        OrgNode org = orgMapper.selectById(req.getOrgId());
        if (org == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "录用部门不存在");
        }

        // 同一候选人「撤回/驳回 → 重新发起」复用同一张单据（沿用原单号），不再插新行，一人始终只有一笔 Offer
        Offer o = offerMapper.selectOne(new LambdaQueryWrapper<Offer>()
                .eq(Offer::getCandidateId, c.getId())
                .eq(Offer::getStatus, STATUS_REJECTED)
                .orderByDesc(Offer::getId)
                .last("limit 1"));
        final boolean reuse = o != null;
        if (!reuse) {
            o = new Offer();
            o.setOfferNo(bizNoService.next("ehr_offer"));
            o.setCandidateId(c.getId());
        }
        o.setJobId(req.getJobId() != null ? req.getJobId() : c.getJobId());
        o.setPosition(req.getPosition().trim());
        o.setSalary(req.getSalary());
        o.setExpectedOnboardDate(onboardDate);
        o.setOrgId(req.getOrgId());
        o.setOrgCode(org.getCode());
        o.setStatus(STATUS_APPROVING);
        o.setRemark(nvl(req.getRemark()));

        final Offer offer = o;
        String previousStage = c.getStage();
        approvalLauncher.inTx(() -> {
            if (reuse) {
                offerMapper.updateById(offer);
            } else {
                offerMapper.insert(offer);
            }
            c.setStage(STAGE_OFFER);
            candidateMapper.updateById(c);
        });

        approvalLauncher.launch(() -> buildOfferStart(offer, c, user), inst -> { }, () -> compensate(offer.getId(), previousStage));
        return toOfferVO(offer, c, null, orgMap());
    }

    /** 撤销审批中的 Offer：先撤审批中心的在途单，再回滚本地状态 */
    @Transactional(rollbackFor = Exception.class)
    public void cancelOffer(Long id) {
        Offer o = requireOffer(id);
        if (!STATUS_APPROVING.equals(o.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有审批中的 Offer 可以撤销");
        }
        Long instId = approvalLauncher.latestRunningId(BIZ_OFFER, String.valueOf(id));
        if (instId == null) {
            instId = approvalLauncher.latestRunningId(BIZ_OFFER_SENIOR, String.valueOf(id));
        }
        SecurityUser user = currentUser();
        if (instId != null) {
            ApprovalActionRequest action = new ApprovalActionRequest();
            action.setOperatorId(user.getAccountId());
            action.setOperatorName(user.getUsername());
            action.setNote("撤销录用 Offer");
            try {
                com.laimengchao.sso.settings.client.dto.R<com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse> resp =
                        approvalApi.withdraw(instId, action);
                if (resp == null || !resp.ok()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败，请稍后重试");
                }
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                throw new BizException(ErrorCode.PARAM_ERROR, "撤回审批失败：" + e.getMessage());
            }
        }
        o.setStatus(STATUS_REJECTED);
        o.setRemark("发起人撤销");
        offerMapper.updateById(o);
        revertCandidate(o.getCandidateId(), STAGE_INTERVIEW);
    }

    /**
     * HR 线下与候选人确认后点「确认 Offer」：APPROVED → CONFIRMED。
     * 确认只代表双方达成一致，真正建员工档案要再点「办理入职」，两步分离便于回退与统计。
     */
    @Transactional(rollbackFor = Exception.class)
    public OfferVO confirmOffer(Long id) {
        Offer o = requireOffer(id);
        if (!STATUS_APPROVED.equals(o.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有审批通过的 Offer 可以确认");
        }
        SecurityUser user = currentUser();
        o.setStatus(STATUS_CONFIRMED);
        o.setConfirmedAt(java.time.LocalDateTime.now());
        o.setConfirmedBy(user.getAccountId());
        offerMapper.updateById(o);
        Candidate c = candidateMapper.selectById(o.getCandidateId());
        if (c != null) {
            c.setStage(STAGE_OFFER);
            c.setLastStageAt(java.time.LocalDateTime.now());
            candidateMapper.updateById(c);
        }
        return toOfferVO(o, c, null, orgMap());
    }

    /** 候选人放弃 Offer：APPROVED/CONFIRMED → DECLINED，候选人回退到面试中 */
    @Transactional(rollbackFor = Exception.class)
    public OfferVO declineOffer(Long id, String reason) {
        Offer o = requireOffer(id);
        if (!STATUS_APPROVED.equals(o.getStatus()) && !STATUS_CONFIRMED.equals(o.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "只有已通过/已确认的 Offer 可以放弃");
        }
        if (o.getEmployeeId() != null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "已生成员工档案，请走人员侧流程处理");
        }
        o.setStatus(STATUS_DECLINED);
        o.setRemark(appendRemark(o.getRemark(), "候选人放弃", reason));
        o.setConfirmedAt(java.time.LocalDateTime.now());
        o.setConfirmedBy(currentUser().getAccountId());
        offerMapper.updateById(o);
        revertCandidate(o.getCandidateId(), STAGE_INTERVIEW);
        return toOfferVO(o, candidateMapper.selectById(o.getCandidateId()), null, orgMap());
    }

    /**
     * 办理入职：CONFIRMED → 生成/复用待入职档案（status=10），回写 employee_id 并复制简历附件。
     * 幂等：已生成过档案直接返回，重复点击不会重复建档（source_offer_id 唯一兜底）。
     */
    @Transactional(rollbackFor = Exception.class)
    public OfferVO onboard(Long id) {
        Offer o = requireOffer(id);
        if (!STATUS_CONFIRMED.equals(o.getStatus())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请先确认 Offer 再办理入职");
        }
        Candidate c = candidateMapper.selectById(o.getCandidateId());
        if (c == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "候选人不存在，无法建档");
        }
        if (o.getEmployeeId() != null) {
            return toOfferVO(o, c, employeeMapper.selectById(o.getEmployeeId()), orgMap());
        }
        Long employeeId = createArchive(o, c);
        o.setEmployeeId(employeeId);
        offerMapper.updateById(o);
        c.setEmployeeId(employeeId);
        candidateMapper.updateById(c);
        return toOfferVO(o, c, employeeMapper.selectById(employeeId), orgMap());
    }

    /**
     * 录用审批终审回调。幂等：同一结果可能重复投递，只有 APPROVING → 终态的那一次生效。
     */
    @Transactional(rollbackFor = Exception.class)
    public void handleOfferApprovalResult(ApprovalCallbackRequest req) {
        Long offerId = parseLongOrNull(req.getBizId());
        if (offerId == null) {
            log.warn("录用审批回调缺少业务ID：{}", req.getBizId());
            return;
        }
        Offer o = offerMapper.selectById(offerId);
        if (o == null) {
            log.warn("录用审批回调的 Offer 不存在：{}", offerId);
            return;
        }
        boolean approved = Boolean.TRUE.equals(req.getApproved())
                || Integer.valueOf(1).equals(req.getResult());
        String finalStatus = approved ? STATUS_APPROVED : STATUS_REJECTED;

        // 条件更新抢终态：重复回调 / 已撤销的单据在这里被吃掉
        int updated = offerMapper.update(null, new LambdaUpdateWrapper<Offer>()
                .eq(Offer::getId, offerId)
                .eq(Offer::getStatus, STATUS_APPROVING)
                .set(Offer::getStatus, finalStatus));
        if (updated == 0) {
            log.info("录用审批回调重复或非在途单据，忽略：offer={} target={}", offerId, finalStatus);
            return;
        }
        o.setStatus(finalStatus);

        if (approved) {
            // 审批通过只代表公司同意录用：Offer 进入「待确认」，等 HR 线下确认后再办理入职
            Candidate c = candidateMapper.selectById(o.getCandidateId());
            if (c != null) {
                c.setStage(STAGE_OFFER);
                c.setLastStageAt(java.time.LocalDateTime.now());
                candidateMapper.updateById(c);
            }
        } else {
            revertCandidate(o.getCandidateId(), STAGE_INTERVIEW);
        }
    }

    /* ---------------- 内部 ---------------- */

    private Long createArchive(Offer o, Candidate c) {
        Long employeeId = employeeService.createPendingArchive(
                com.laimengchao.sso.ehr.module.employee.dto.PendingArchiveCommand.builder()
                        .name(c.getName())
                        .mobile(c.getMobile())
                        // 邮箱不沿用招聘简历里的个人邮箱，统一按系统规则（姓名拼音@公司域名）生成
                        .gender(c.getGender())
                        .birthday(c.getBirthday())
                        .idCard(c.getIdCard())
                        .education(c.getEducation())
                        .orgId(o.getOrgId())
                        .position(o.getPosition())
                        .hireDate(o.getExpectedOnboardDate())
                        .remark("招聘录用转入：" + nvl(o.getPosition()))
                        .source(EmployeeServiceImpl.SOURCE_RECRUIT)
                        .sourceOfferId(o.getId())
                        .build());
        if (c.getResumeFileId() != null) {
            try {
                attachmentService.copyTo(c.getResumeFileId(), "EMPLOYEE", employeeId);
            } catch (Exception e) {
                log.warn("复制候选人简历附件失败 candidate={} file={}", c.getId(), c.getResumeFileId(), e);
            }
        }
        return employeeId;
    }

    private ApprovalStartRequest buildOfferStart(Offer o, Candidate c, SecurityUser user) {
        String bizType = o.getSalary() != null && salaryThreshold != null
                && o.getSalary().compareTo(salaryThreshold) > 0 ? BIZ_OFFER_SENIOR : BIZ_OFFER;
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(bizType);
        dto.setBizId(String.valueOf(o.getId()));
        dto.setBizNo(String.valueOf(o.getId()));
        // 本单据的 bizId 就是 Offer ID；主体填 Offer ID，避免审批中心按 orgId 误当主体
        dto.setSubjectId(String.valueOf(o.getId()));
        dto.setBizIdKind("DOC");
        dto.setTitle("录用审批 · " + nvl(c.getName()) + " · " + nvl(o.getPosition()));
        dto.setApplicantId(user.getAccountId());
        dto.setApplicantName(user.getUsername());
        dto.setApplicantOrgId(o.getOrgId());
        dto.setOrgPath(orgPathOf(o.getOrgId()));
        dto.setCallbackUrl(selfBaseUrl + CALLBACK_PATH);

        Map<String, Object> form = new LinkedHashMap<>();
        form.put("offerId", String.valueOf(o.getId()));
        form.put("candidateId", String.valueOf(c.getId()));
        form.put("name", nvl(c.getName()));
        form.put("mobile", nvl(c.getMobile()));
        form.put("position", nvl(o.getPosition()));
        form.put("salary", o.getSalary());
        form.put("expectedOnboardDate", o.getExpectedOnboardDate() == null ? null : o.getExpectedOnboardDate().toString());
        form.put("orgId", String.valueOf(o.getOrgId()));
        form.put("orgPath", orgPathOf(o.getOrgId()));
        form.put("remark", nvl(o.getRemark()));
        form.put("submitter", user.getUsername());
        dto.setFormData(form);
        return dto;
    }

    /** 远程发起被确认失败后的补偿：撤销本地 Offer，候选人回退到提交前阶段 */
    private void compensate(Long offerId, String previousStage) {
        offerMapper.update(null, new LambdaUpdateWrapper<Offer>()
                .eq(Offer::getId, offerId)
                .eq(Offer::getStatus, STATUS_APPROVING)
                .set(Offer::getStatus, STATUS_REJECTED)
                .set(Offer::getRemark, "发起审批失败，系统自动撤销"));
        Offer o = offerMapper.selectById(offerId);
        if (o != null) {
            revertCandidate(o.getCandidateId(), previousStage);
        }
    }

    private void revertCandidate(Long candidateId, String stage) {
        if (candidateId == null) {
            return;
        }
        String target = STAGES.contains(stage) ? stage : STAGE_INTERVIEW;
        candidateMapper.update(null, new LambdaUpdateWrapper<Candidate>()
                .eq(Candidate::getId, candidateId)
                .set(Candidate::getStage, target));
    }

    private void applyCandidate(Candidate c, CandidateRequest req, String stage) {
        String previous = c.getStage();
        c.setName(req.getName().trim());
        c.setMobile(nvl(req.getMobile()));
        c.setEmail(nvl(req.getEmail()));
        c.setSource(nvl(req.getSource()).isBlank() ? "OTHER" : req.getSource().trim());
        c.setPosition(req.getPosition().trim());
        c.setOrgId(req.getOrgId());
        c.setStage(stage);
        c.setRemark(nvl(req.getRemark()));
        c.setJobId(req.getJobId());
        c.setGender(req.getGender());
        c.setBirthday(req.getBirthday());
        c.setEducation(nvl(req.getEducation()));
        c.setSchool(nvl(req.getSchool()));
        c.setMajor(nvl(req.getMajor()));
        c.setWorkYears(req.getWorkYears() == null ? null
                : req.getWorkYears().setScale(1, java.math.RoundingMode.HALF_UP));
        c.setCurrentCompany(nvl(req.getCurrentCompany()));
        c.setExpectedSalary(req.getExpectedSalary());
        // 列表下发的证件号是掩码，编辑回传时不要用掩码覆盖真实值
        String incomingIdCard = nvl(req.getIdCard()).trim();
        if (!(c.getId() != null && incomingIdCard.contains("*"))) {
            c.setIdCard(incomingIdCard);
        }
        c.setResumeFileId(req.getResumeFileId());
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        if (c.getId() == null) {
            c.setAppliedAt(now);
            c.setLastStageAt(now);
        } else if (!stage.equals(previous)) {
            c.setLastStageAt(now);
        }
    }

    private String normalizedStage(String stage, String fallback) {
        if (stage == null || stage.isBlank()) {
            return fallback;
        }
        String s = stage.trim().toUpperCase();
        if (!STAGES.contains(s)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "未知的候选人阶段：" + stage);
        }
        return s;
    }

    private boolean hasActiveOffer(Long candidateId) {
        Long cnt = offerMapper.selectCount(new LambdaQueryWrapper<Offer>()
                .eq(Offer::getCandidateId, candidateId)
                .in(Offer::getStatus, ACTIVE_OFFER_STATUSES));
        return cnt != null && cnt > 0;
    }

    private Offer activeOffer(Long candidateId) {
        List<Offer> list = offerMapper.selectList(new LambdaQueryWrapper<Offer>()
                .eq(Offer::getCandidateId, candidateId)
                .in(Offer::getStatus, ACTIVE_OFFER_STATUSES)
                .orderByDesc(Offer::getCreatedAt)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 每位候选人最近一张 Offer（含已驳回/已放弃）：驳回后也要能按 offerId 查审批单看驳回原因 */
    private Map<Long, Offer> latestOffers(List<Long> candidateIds) {
        if (candidateIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Offer> map = new HashMap<>();
        for (Offer o : offerMapper.selectList(new LambdaQueryWrapper<Offer>()
                .in(Offer::getCandidateId, candidateIds)
                .orderByDesc(Offer::getId))) {
            map.putIfAbsent(o.getCandidateId(), o);
        }
        return map;
    }

    private Candidate requireCandidate(Long id) {
        Candidate c = candidateMapper.selectById(id);
        if (c == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "候选人不存在");
        }
        return c;
    }

    private Offer requireOffer(Long id) {
        Offer o = offerMapper.selectById(id);
        if (o == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "Offer 不存在");
        }
        return o;
    }

    private CandidateVO toCandidateVO(Candidate c, Offer offer, Map<Long, OrgNode> orgMap) {
        CandidateVO vo = new CandidateVO();
        vo.setId(String.valueOf(c.getId()));
        vo.setName(nvl(c.getName()));
        vo.setMobile(nvl(c.getMobile()));
        vo.setEmail(nvl(c.getEmail()));
        vo.setSource(nvl(c.getSource()));
        vo.setPosition(nvl(c.getPosition()));
        vo.setOrgId(c.getOrgId() == null ? null : String.valueOf(c.getOrgId()));
        vo.setOrgPath(orgPathOf(c.getOrgId(), orgMap));
        vo.setStage(nvl(c.getStage()));
        vo.setOwnerId(c.getOwnerId() == null ? null : String.valueOf(c.getOwnerId()));
        vo.setOwnerName(nvl(c.getOwnerName()));
        vo.setRemark(nvl(c.getRemark()));
        // 只有审批中/待确认/已确认才算「占用候选人」；最近一张已驳回的 Offer 仅用于展示驳回原因入口
        vo.setHasActiveOffer(offer != null && ACTIVE_OFFER_STATUSES.contains(offer.getStatus()));
        vo.setOfferId(offer == null ? null : String.valueOf(offer.getId()));
        vo.setOfferStatus(offer == null ? null : offer.getStatus());
        vo.setCreatedAt(c.getCreatedAt() == null ? null : c.getCreatedAt().toString());
        vo.setJobId(c.getJobId() == null ? null : String.valueOf(c.getJobId()));
        vo.setGender(c.getGender());
        vo.setBirthday(c.getBirthday() == null ? null : c.getBirthday().toString());
        vo.setEducation(nvl(c.getEducation()));
        vo.setSchool(nvl(c.getSchool()));
        vo.setMajor(nvl(c.getMajor()));
        vo.setWorkYears(c.getWorkYears() == null ? null : c.getWorkYears().toPlainString());
        vo.setCurrentCompany(nvl(c.getCurrentCompany()));
        vo.setExpectedSalary(c.getExpectedSalary() == null ? null : c.getExpectedSalary().toPlainString());
        vo.setIdCard(com.laimengchao.sso.utils.SensitiveMasker.maskIdCard(nvl(c.getIdCard())));
        vo.setResumeFileId(c.getResumeFileId() == null ? null : String.valueOf(c.getResumeFileId()));
        vo.setResumeFileName(c.getResumeFileId() == null ? null : attachmentService.nameOf(c.getResumeFileId()));
        vo.setEmployeeId(c.getEmployeeId() == null ? null : String.valueOf(c.getEmployeeId()));
        vo.setAppliedAt(c.getAppliedAt() == null ? null : c.getAppliedAt().toString());
        vo.setLastStageAt(c.getLastStageAt() == null ? null : c.getLastStageAt().toString());
        return vo;
    }

    private String employeeStatusLabel(Integer status) {
        com.laimengchao.sso.ehr.module.employee.constant.EmployeeStatus s =
                com.laimengchao.sso.ehr.module.employee.constant.EmployeeStatus.of(status);
        return s == null ? null : s.getLabel();
    }

    private String appendRemark(String old, String label, String reason) {
        String add = label + (reason == null || reason.isBlank() ? "" : "：" + reason.trim());
        String text = nvl(old).isBlank() ? add : nvl(old) + "；" + add;
        return text.length() > 255 ? text.substring(0, 255) : text;
    }

    private OfferVO toOfferVO(Offer o, Candidate c, Employee emp, Map<Long, OrgNode> orgMap) {
        OfferVO vo = new OfferVO();
        vo.setId(String.valueOf(o.getId()));
        vo.setOfferNo(nvl(o.getOfferNo()));
        vo.setCandidateId(String.valueOf(o.getCandidateId()));
        vo.setCandidateName(c == null ? "" : nvl(c.getName()));
        vo.setCandidateMobile(c == null ? "" : nvl(c.getMobile()));
        vo.setPosition(nvl(o.getPosition()));
        vo.setSalary(o.getSalary() == null ? "" : o.getSalary().toPlainString());
        vo.setExpectedOnboardDate(o.getExpectedOnboardDate() == null ? null : o.getExpectedOnboardDate().toString());
        vo.setOrgId(o.getOrgId() == null ? null : String.valueOf(o.getOrgId()));
        vo.setOrgPath(orgPathOf(o.getOrgId(), orgMap));
        vo.setStatus(nvl(o.getStatus()));
        vo.setRemark(nvl(o.getRemark()));
        vo.setEmployeeId(o.getEmployeeId() == null ? null : String.valueOf(o.getEmployeeId()));
        vo.setEmployeeName(emp == null ? null : nvl(emp.getName()));
        vo.setEmployeeStatus(emp == null || emp.getStatus() == null ? null : String.valueOf(emp.getStatus()));
        vo.setCreatedAt(o.getCreatedAt() == null ? null : o.getCreatedAt().toString());
        vo.setJobId(o.getJobId() == null ? null : String.valueOf(o.getJobId()));
        vo.setConfirmedAt(o.getConfirmedAt() == null ? null : o.getConfirmedAt().toString());
        vo.setConfirmedBy(o.getConfirmedBy() == null ? null : String.valueOf(o.getConfirmedBy()));
        return vo;
    }

    private Map<Long, OrgNode> orgMap() {
        Map<Long, OrgNode> map = new HashMap<>();
        for (OrgNode n : orgMapper.selectList(new LambdaQueryWrapper<OrgNode>())) {
            map.put(n.getId(), n);
        }
        return map;
    }

    private String orgPathOf(Long orgId) {
        return orgPathOf(orgId, orgMap());
    }

    /** 组织全路径，如「集团 / 子公司 / 研发部」；节点不存在返回空串 */
    private String orgPathOf(Long orgId, Map<Long, OrgNode> orgs) {
        if (orgId == null) {
            return "";
        }
        OrgNode node = orgs.get(orgId);
        if (node == null) {
            return "";
        }
        List<String> names = new ArrayList<>();
        if (node.getPath() != null) {
            for (String part : node.getPath().split("/")) {
                if (part.isBlank()) {
                    continue;
                }
                try {
                    OrgNode p = orgs.get(Long.valueOf(part));
                    if (p != null) {
                        names.add(nvl(p.getName()));
                    }
                } catch (NumberFormatException ignored) {
                    // 脏 path 跳过
                }
            }
        }
        if (names.isEmpty()) {
            names.add(nvl(node.getName()));
        }
        return String.join(" / ", names);
    }

    private SecurityUser currentUser() {
        return SecurityUtils.currentUser().orElseThrow(() ->
                new BizException(ErrorCode.UNAUTHORIZED));
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "日期格式应为 yyyy-MM-dd");
        }
    }

    private static Long parseLongOrNull(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
