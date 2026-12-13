package com.laimengchao.sso.settings.module.approval.service.impl;

import com.laimengchao.sso.settings.module.approval.service.ApprovalQueryService;
import com.laimengchao.sso.settings.module.approval.service.ApprovalEngine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.module.approval.constant.InstanceStatus;
import com.laimengchao.sso.settings.module.approval.constant.TaskStatus;
import com.laimengchao.sso.settings.module.approval.entity.ApprAction;
import com.laimengchao.sso.settings.module.approval.entity.ApprInstance;
import com.laimengchao.sso.settings.module.approval.entity.ApprTask;
import com.laimengchao.sso.settings.module.approval.mapper.ApprActionMapper;
import com.laimengchao.sso.settings.module.approval.mapper.ApprInstanceMapper;
import com.laimengchao.sso.settings.module.approval.mapper.ApprTaskMapper;
import com.laimengchao.sso.settings.module.approval.model.ApprovalSnapshot;
import com.laimengchao.sso.settings.module.approval.vo.ApprovalInstanceVO;
import com.laimengchao.sso.settings.module.approval.vo.ApprovalTaskVO;
import com.laimengchao.sso.settings.module.approval.vo.StepBriefVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 审批查询：详情、待办五视图（含「已审批」）、流水。
 * <p>
 * 「待我审批」只认 (approver_id = 我, status = 待办)——审批权限由任务分配决定，不靠权限点，
 * 否则每个业务应用都得给全员配一次 settings 的角色。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalQueryServiceImpl implements ApprovalQueryService {

    private final ApprInstanceMapper instanceMapper;
    private final ApprTaskMapper taskMapper;
    private final ApprActionMapper actionMapper;
    private final ApprovalEngine engine;
    private final ObjectMapper objectMapper;

    /** 实例详情：步骤条 + 分支任务 + 表单快照 */
    public ApprovalInstanceVO detail(Long instanceId, Long viewerId) {
        ApprInstance inst = engine.require(instanceId);
        requireParticipant(inst, viewerId);
        return assembleDetail(inst, viewerId);
    }

    /**
     * 业务单据追溯场景详情：上游已按业务权限码校验，经内部令牌访问，跳过参与者校验。
     * 与 detail() 共用同一份数据组装，仅可见性判定不同。
     */
    @Override
    public ApprovalInstanceVO detailForBiz(Long instanceId, Long viewerId) {
        ApprInstance inst = engine.require(instanceId);
        return assembleDetail(inst, viewerId);
    }

    private ApprovalInstanceVO assembleDetail(ApprInstance inst, Long viewerId) {
        List<ApprTask> tasks = taskMapper.selectList(Wrappers.<ApprTask>lambdaQuery()
                .eq(ApprTask::getInstanceId, inst.getId())
                .orderByAsc(ApprTask::getStepSeq)
                .orderByAsc(ApprTask::getNodeSeq)
                .orderByAsc(ApprTask::getSeqInNode));
        return toVO(inst, viewerId, tasks);
    }

    /** 详情和渲染上下文共用同一参与人口径：申请人、审批/抄送人、委托人均可查看。 */
    public void requireParticipant(ApprInstance inst, Long viewerId) {
        if (viewerId != null && viewerId.equals(inst.getApplicantId())) {
            return;
        }
        Long participants = viewerId == null ? 0L : taskMapper.selectCount(Wrappers.<ApprTask>lambdaQuery()
                .eq(ApprTask::getInstanceId, inst.getId())
                .and(w -> w.eq(ApprTask::getApproverId, viewerId)
                        .or().eq(ApprTask::getDelegateOwnerId, viewerId)));
        if (participants == null || participants == 0) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看该审批单");
        }
    }

    /**
     * 五视图（真分页）。
     *
     * @param scope pending 待我审批（含代收） / approved 已审批 / mine 我发起 /
     *              cc 抄送我 / delegated 我委托出去的
     * <p>
     * 性能要点：符合「我身份」的任务可能有几万条（线上单个账号 delegated 8.2 万、
     * approved 7.4 万）。旧实现先把这些任务全量 selectList 到 JVM、去重成几万个实例 ID，
     * 再拼成巨型 IN (...) 下推——反序列化 + 5 万参数 SQL + 大 IN 全表扫，直接 20s 超时。
     * 现在改为 {@code id IN (SELECT instance_id FROM appr_task WHERE ...)} 子查询下推：
     * 去重、过滤、总数统计全部留在数据库，JVM 只拿当前页 10 行。
     * 配套索引：appr_task(delegate_owner_id,instance_id)、appr_instance(created_at,id)。
     */
    public PageResult<ApprovalInstanceVO> list(Long accountId, String scope,
                                               int page, int size, String keyword) {
        String s = scope == null ? "pending" : scope;
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 200);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();

        LambdaQueryWrapper<ApprInstance> q = Wrappers.<ApprInstance>lambdaQuery()
                // 已撤回的实例只留档，不进入任何视图列表（下推到 SQL，参与 total 统计）
                .ne(ApprInstance::getStatus, InstanceStatus.WITHDRAWN.getCode());

        switch (s) {
            case "mine" -> q.eq(ApprInstance::getApplicantId, accountId);
            case "approved" ->
                    // 「已审批」只认我作为审批人真正点过通过/驳回的 APPROVE 任务：
                    // 抄送(CC)不是审批、转办/作废/跳过也不算我审过这张单。
                    q.inSql(ApprInstance::getId,
                            "SELECT instance_id FROM appr_task WHERE approver_id=" + accountId
                                    + " AND task_kind='APPROVE' AND status IN ("
                                    + TaskStatus.APPROVED.getCode() + "," + TaskStatus.REJECTED.getCode() + ")");
            case "cc" -> q.inSql(ApprInstance::getId,
                    "SELECT instance_id FROM appr_task WHERE approver_id=" + accountId
                            + " AND task_kind='CC'");
            case "delegated" -> q.inSql(ApprInstance::getId,
                    "SELECT instance_id FROM appr_task WHERE delegate_owner_id=" + accountId);
            default -> q.inSql(ApprInstance::getId,
                    "SELECT instance_id FROM appr_task WHERE approver_id=" + accountId
                            + " AND status=" + TaskStatus.PENDING.getCode()
                            + " AND task_kind='APPROVE'");
        }

        // keyword 模糊匹配单号 / 标题：实例表有 appr_no、biz_no、title 三列
        q.and(kw != null, w -> w.like(ApprInstance::getApprNo, kw)
                .or().like(ApprInstance::getBizNo, kw)
                .or().like(ApprInstance::getTitle, kw));

        switch (s) {
            case "pending" ->
                    // 待办按「谁在等我」排序：越早提交越靠前，避免老单被埋
                    q.orderByAsc(ApprInstance::getCreatedAt).orderByAsc(ApprInstance::getId);
            case "approved" ->
                    // 原按任务 actedAt 倒序（我最近处理的在前）；实例层没有我的 actedAt，
                    // 用实例最近更新时间作为等价代理，仍保持「最近审过的在前」。
                    q.orderByDesc(ApprInstance::getUpdatedAt).orderByDesc(ApprInstance::getId);
            default -> q.orderByDesc(ApprInstance::getCreatedAt).orderByDesc(ApprInstance::getId);
        }

        Page<ApprInstance> pg = instanceMapper.selectPage(new Page<>(pageNo, pageSize), q);
        List<ApprInstance> pageRows = pg.getRecords();
        // 批量预加载当前页任务：替代 toVO 内每行一次 selectList 的 N+1（10 行 = 10 次查询）。
        Map<Long, List<ApprTask>> tasksByInst = preloadTasks(pageRows);
        List<ApprovalInstanceVO> records = pageRows.stream()
                .map(inst -> toVO(inst, accountId, tasksByInst.getOrDefault(inst.getId(), List.of())))
                .collect(Collectors.toList());
        return PageResult.of(records, pg.getTotal(), pg.getCurrent(), pg.getSize());
    }

    /** 当前页实例的任务一次性查出，按 instance_id 分组；空页直接返回空 Map */
    private Map<Long, List<ApprTask>> preloadTasks(List<ApprInstance> pageRows) {
        if (pageRows.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = pageRows.stream().map(ApprInstance::getId).collect(Collectors.toList());
        List<ApprTask> tasks = taskMapper.selectList(Wrappers.<ApprTask>lambdaQuery()
                .in(ApprTask::getInstanceId, ids)
                .orderByAsc(ApprTask::getStepSeq)
                .orderByAsc(ApprTask::getNodeSeq)
                .orderByAsc(ApprTask::getSeqInNode));
        return tasks.stream().collect(Collectors.groupingBy(ApprTask::getInstanceId));
    }

    public List<ApprAction> actions(Long instanceId) {
        return actionMapper.selectList(Wrappers.<ApprAction>lambdaQuery()
                .eq(ApprAction::getInstanceId, instanceId)
                .orderByAsc(ApprAction::getCreatedAt));
    }

    // ================================================================ 转换

    public ApprovalInstanceVO toVO(ApprInstance inst, Long viewerId) {
        List<ApprTask> tasks = taskMapper.selectList(Wrappers.<ApprTask>lambdaQuery()
                .eq(ApprTask::getInstanceId, inst.getId())
                .orderByAsc(ApprTask::getStepSeq)
                .orderByAsc(ApprTask::getNodeSeq)
                .orderByAsc(ApprTask::getSeqInNode));
        return toVO(inst, viewerId, tasks);
    }

    /** 任务由调用方预加载传入：列表页一次查整页、详情查单条，避免逐行 N+1 */
    public ApprovalInstanceVO toVO(ApprInstance inst, Long viewerId, List<ApprTask> tasks) {
        ApprovalInstanceVO vo = new ApprovalInstanceVO();
        vo.setId(inst.getId());
        vo.setBizType(inst.getBizType());
        vo.setBizName(inst.getBizName());
        vo.setBizId(inst.getBizId());
        vo.setBizNo(inst.getBizNo());
        vo.setApprNo(inst.getApprNo());
        vo.setTitle(inst.getTitle());
        vo.setApplicantId(inst.getApplicantId());
        vo.setApplicantName(inst.getApplicantName());
        vo.setApplicantOrgId(inst.getApplicantOrgId());
        vo.setOrgPath(inst.getOrgPath());
        vo.setTemplateCode(inst.getTemplateCode());
        vo.setTemplateVersion(inst.getTemplateVersion());
        vo.setStatus(inst.getStatus());
        InstanceStatus st = InstanceStatus.of(inst.getStatus());
        vo.setStatusName(st == null ? "" : st.getLabel());
        vo.setCurrentStep(inst.getCurrentStep());
        vo.setTotalStep(inst.getTotalStep());
        vo.setCallbackStatus(inst.getCallbackStatus());
        vo.setCreatedAt(inst.getCreatedAt());
        vo.setFinishedAt(inst.getFinishedAt());
        vo.setFormData(readFormData(inst));

        List<ApprovalTaskVO> taskVOs = new ArrayList<>();
        ApprTask myDone = null;
        for (ApprTask t : tasks) {
            taskVOs.add(toTaskVO(t));
            boolean isMine = viewerId != null && viewerId.equals(t.getApproverId())
                    && "APPROVE".equals(t.getTaskKind());
            if (isMine && TaskStatus.PENDING.getCode().equals(t.getStatus())) {
                vo.setMyTaskId(t.getId());
            }
            // 同一张单上我可能审过多步/被加签，取最近一次通过或驳回作为「我的审批结果」
            if (isMine && (TaskStatus.APPROVED.getCode().equals(t.getStatus())
                    || TaskStatus.REJECTED.getCode().equals(t.getStatus()))
                    && (myDone == null || actedLater(t, myDone))) {
                myDone = t;
            }
        }
        if (myDone != null) {
            TaskStatus ts = TaskStatus.of(myDone.getStatus());
            vo.setMyApprovalStatus(myDone.getStatus());
            vo.setMyApprovalStatusName(ts == null ? "" : ts.getLabel());
            vo.setMyApprovalStepName(myDone.getStepName());
            vo.setMyApprovalOpinion(myDone.getOpinion());
            vo.setMyApprovalAt(myDone.getActedAt());
        }
        vo.setTasks(taskVOs);
        vo.setSteps(buildSteps(inst, tasks));
        return vo;
    }

    /**
     * v5：步骤条带 branchPath / depth / parentNodeId，前端据此画树。
     * 状态不再用「全局 seq > currentStep」判断——分支子链的 seq 夹在主干中间，
     * 那样会让还没轮到的主干节点误判成 TODO，也会让已完成的分支节点误判成 CURRENT。
     * 改为：先看本步骤有没有待办，再看同路径里是否已经走到过这一步。
     */
    private List<StepBriefVO> buildSteps(ApprInstance inst, List<ApprTask> tasks) {
        List<StepBriefVO> steps = new ArrayList<>();
        ApprovalSnapshot snap;
        try {
            snap = objectMapper.readValue(inst.getSnapshot(), ApprovalSnapshot.class);
        } catch (Exception e) {
            log.warn("快照解析失败：instance={}", inst.getId());
            return steps;
        }
        boolean finished = !InstanceStatus.RUNNING.getCode().equals(inst.getStatus());
        boolean approved = InstanceStatus.APPROVED.getCode().equals(inst.getStatus());

        for (ApprovalSnapshot.Step s : snap.getSteps()) {
            String path = s.path();
            List<ApprTask> mine = tasks.stream()
                    .filter(t -> s.getSeq() != null && s.getSeq().equals(t.getStepSeq()))
                    .filter(t -> "APPROVE".equals(t.getTaskKind()))
                    .collect(Collectors.toList());
            boolean anyPending = mine.stream().anyMatch(t -> TaskStatus.PENDING.getCode().equals(t.getStatus()));
            // 同路径里出现过的最大步骤号：用于区分「条件跳过了」与「还没走到」
            int maxSeqInPath = tasks.stream()
                    .filter(t -> path.equals(t.getBranchPath() == null ? "" : t.getBranchPath()))
                    .filter(t -> "APPROVE".equals(t.getTaskKind()))
                    .mapToInt(t -> t.getStepSeq() == null ? 0 : t.getStepSeq())
                    .max().orElse(-1);
            List<ApprTask> pathTasks = tasks.stream()
                    .filter(t -> path.equals(t.getBranchPath() == null ? "" : t.getBranchPath()))
                    .filter(t -> "APPROVE".equals(t.getTaskKind()))
                    .collect(Collectors.toList());
            boolean pathPending = pathTasks.stream()
                    .anyMatch(t -> TaskStatus.PENDING.getCode().equals(t.getStatus()));

            StepBriefVO brief = new StepBriefVO();
            brief.setSeq(s.getSeq());
            brief.setName(s.getName());
            brief.setConditionDesc(nullToEmpty(s.getConditionExpr()));
            brief.setBranchPath(path);
            brief.setDepth(s.depth());
            brief.setParentNodeId(ApprovalSnapshot.lastNodeId(path) == null
                    ? null : String.valueOf(ApprovalSnapshot.lastNodeId(path)));
            brief.setIsGateway(s.isGateway());
            brief.setBranchName(branchName(snap, path));
            brief.setWaitingJoin(!path.isEmpty() && !pathTasks.isEmpty() && !pathPending && !finished);

            if (anyPending && !finished) {
                brief.setState("CURRENT");
            } else if (!mine.isEmpty()) {
                brief.setState("DONE");
            } else if (finished && approved) {
                brief.setState("DONE");
            } else if (maxSeqInPath >= (s.getSeq() == null ? Integer.MAX_VALUE : s.getSeq())) {
                brief.setState("SKIPPED");   // 走到过却没派单：条件不满足 / 无人可审
            } else {
                brief.setState("TODO");
            }
            steps.add(brief);
        }
        return steps;
    }

    /** 分支展示名：取该路径最后一段 nodeId 对应的节点名（条件描述优先） */
    private String branchName(ApprovalSnapshot snap, String path) {
        Long nodeId = ApprovalSnapshot.lastNodeId(path);
        if (nodeId == null) {
            return "";
        }
        for (ApprovalSnapshot.Step s : snap.getSteps()) {
            for (ApprovalSnapshot.Node n : s.getNodes()) {
                if (nodeId.equals(n.getNodeId())) {
                    String cond = nullToEmpty(n.getConditionExpr());
                    return cond.isEmpty() ? nullToEmpty(n.getName()) : nullToEmpty(n.getName()) + "（" + cond + "）";
                }
            }
        }
        return "";
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** actedAt 为空视为更早；历史数据可能没有处理时间 */
    private static boolean actedLater(ApprTask a, ApprTask b) {
        if (a.getActedAt() == null) {
            return false;
        }
        return b.getActedAt() == null || a.getActedAt().isAfter(b.getActedAt());
    }

    public ApprovalTaskVO toTaskVO(ApprTask t) {
        ApprovalTaskVO vo = new ApprovalTaskVO();
        vo.setId(t.getId());
        vo.setInstanceId(t.getInstanceId());
        vo.setStepSeq(t.getStepSeq());
        vo.setStepName(t.getStepName());
        vo.setNodeSeq(t.getNodeSeq());
        vo.setNodeName(t.getNodeName());
        vo.setParentNodeId(t.getParentNodeId());
        vo.setBranchPath(t.getBranchPath());
        vo.setDepth(t.getDepth());
        vo.setApproverId(t.getApproverId());
        vo.setApproverName(t.getApproverName());
        vo.setApproverSource(t.getApproverSource());
        vo.setDelegateOwnerName(t.getDelegateOwnerName());
        vo.setTaskKind(t.getTaskKind());
        vo.setStatus(t.getStatus());
        TaskStatus ts = TaskStatus.of(t.getStatus());
        vo.setStatusName(ts == null ? "" : ts.getLabel());
        vo.setApproveMode(t.getApproveMode());
        vo.setSeqInNode(t.getSeqInNode());
        vo.setOpinion(t.getOpinion());
        vo.setActedAt(t.getActedAt());
        vo.setCreatedAt(t.getCreatedAt());
        return vo;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readFormData(ApprInstance inst) {
        if (inst.getFormData() == null || inst.getFormData().isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(inst.getFormData(), Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }
}
