package com.laimengchao.sso.settings.module.approval.service.impl;

import com.laimengchao.sso.settings.module.approval.service.ApprovalMoveService;
import com.laimengchao.sso.settings.module.approval.service.ApprovalEngine;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.settings.common.SettingsErrorCode;
import com.laimengchao.sso.settings.module.approval.constant.ActionType;
import com.laimengchao.sso.settings.module.approval.constant.ApproveMode;
import com.laimengchao.sso.settings.module.approval.constant.InstanceStatus;
import com.laimengchao.sso.settings.module.approval.constant.TaskStatus;
import com.laimengchao.sso.settings.module.approval.dto.ApprovalActionRequest;
import com.laimengchao.sso.settings.module.approval.entity.ApprDelegate;
import com.laimengchao.sso.settings.module.approval.entity.ApprInstance;
import com.laimengchao.sso.settings.module.approval.entity.ApprTask;
import com.laimengchao.sso.settings.module.approval.entity.BizScene;
import com.laimengchao.sso.settings.module.approval.mapper.ApprDelegateMapper;
import com.laimengchao.sso.settings.module.approval.mapper.ApprTaskMapper;
import com.laimengchao.sso.settings.module.approval.mapper.BizSceneMapper;
import com.laimengchao.sso.settings.module.notice.service.NoticeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 审批移交：转办、加签、抄送，以及委托设置。
 * <p>
 * 三者的差别，别混：
 * <ul>
 *   <li><b>转办</b>——把「这一条」任务永久给别人，我不再负责</li>
 *   <li><b>加签</b>——在「这一步」再插一个人，他必须也审（节点临时变成会签）</li>
 *   <li><b>委托</b>——一段时间内「所有」单子都自动派给别人，任务上仍记着我是原审批人（显示「代 X」）</li>
 * </ul>
 * 全部动作都写 appr_action，事后可追溯谁把单子挪走了。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalMoveServiceImpl implements ApprovalMoveService {

    /** 单条任务最多转办 5 次，防止踢皮球 */
    private static final int MAX_TRANSFER = 5;

    private final ApprTaskMapper taskMapper;
    private final ApprDelegateMapper delegateMapper;
    private final BizSceneMapper sceneMapper;
    private final ApprovalEngine engine;
    private final NoticeService noticeService;

    // ================================================================ 转办

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Long taskId, ApprovalActionRequest req) {
        ApprTask task = requirePending(taskId, req.getOperatorId());
        ApprInstance inst = engine.require(task.getInstanceId());
        if (req.getTargetId() == null) {
            throw new BizException(SettingsErrorCode.APPROVAL_TASK_NOT_FOUND, "转办目标不能为空");
        }
        if (req.getTargetId().equals(task.getApproverId())) {
            throw new BizException(SettingsErrorCode.APPROVAL_TASK_NOT_FOUND, "不能转办给自己");
        }
        long transferCount = taskMapper.selectCount(Wrappers.<ApprTask>lambdaQuery()
                .eq(ApprTask::getInstanceId, task.getInstanceId())
                .eq(ApprTask::getStepSeq, task.getStepSeq())
                .eq(ApprTask::getNodeId, task.getNodeId()));
        if (transferCount > MAX_TRANSFER) {
            // 防「踢皮球」：同一节点转办次数超上限
            log.warn("审批转办次数超限已拒绝：instance={} task={} operator={} count={}",
                    task.getInstanceId(), taskId, req.getOperatorId(), transferCount);
            throw new BizException(SettingsErrorCode.APPROVAL_TRANSFER_LIMIT);
        }

        task.setStatus(TaskStatus.TRANSFERRED.getCode());
        task.setOpinion("转办：" + safe(req.getNote()));
        taskMapper.updateById(task);
        // 原审批人已把任务交出去，他的待办立即清掉
        noticeService.markBizHandled(inst.getBizType(), String.valueOf(inst.getId()), task.getApproverId());

        ApprTask next = copyTask(task);
        next.setApproverId(req.getTargetId());
        next.setApproverName(safe(req.getTargetName()));
        next.setApproverSource("USER");
        next.setDelegateOwnerId(null);
        next.setDelegateOwnerName("");
        taskMapper.insert(next);
        // 接手人需要拿到新的审批待办
        engine.notifyTask(inst, next);

        engine.logAction(task.getInstanceId(), task.getId(), task.getStepSeq(),
                req.getOperatorId(), req.getOperatorName(), ActionType.TRANSFER,
                req.getTargetId(), req.getTargetName(), req.getNote());
        log.info("审批转办完成：instance={} task={} from={} to={} target={}",
                task.getInstanceId(), taskId, req.getOperatorId(), req.getTargetId(), req.getTargetName());
    }

    // ================================================================ 加签

    @Transactional(rollbackFor = Exception.class)
    public void addSign(Long taskId, ApprovalActionRequest req) {
        ApprTask task = requirePending(taskId, req.getOperatorId());
        ApprInstance inst = engine.require(task.getInstanceId());
        if (req.getTargetId() == null) {
            throw new BizException(SettingsErrorCode.APPROVAL_TASK_NOT_FOUND, "加签目标不能为空");
        }
        // 加签的人必须也审：把同节点尚在待办的任务整体转成会签语义，
        // 否则在「或签」节点上加签等于没加——原来的或签一人通过就把节点走完了。
        List<ApprTask> pending = taskMapper.selectList(Wrappers.<ApprTask>lambdaQuery()
                .eq(ApprTask::getInstanceId, task.getInstanceId())
                .eq(ApprTask::getStepSeq, task.getStepSeq())
                .eq(ApprTask::getNodeId, task.getNodeId())
                .eq(ApprTask::getStatus, TaskStatus.PENDING.getCode()));
        for (ApprTask t : pending) {
            t.setApproveMode(ApproveMode.ALL.name());
            taskMapper.updateById(t);
        }

        ApprTask added = copyTask(task);
        added.setApproverId(req.getTargetId());
        added.setApproverName(safe(req.getTargetName()));
        added.setApproverSource("USER");
        added.setApproveMode(ApproveMode.ALL.name());
        // 前加签排在前面，后加签排在后面
        int base = task.getSeqInNode() == null ? 0 : task.getSeqInNode();
        added.setSeqInNode("BEFORE".equalsIgnoreCase(req.getPosition()) ? Math.max(base - 1, 0) : base + 1);
        taskMapper.insert(added);
        // 被加签的人同样要审批，补发他的待办
        engine.notifyTask(inst, added);

        engine.logAction(task.getInstanceId(), task.getId(), task.getStepSeq(),
                req.getOperatorId(), req.getOperatorName(), ActionType.ADD_SIGN,
                req.getTargetId(), req.getTargetName(), req.getNote());
        log.info("审批加签完成：instance={} task={} target={} position={} 会签人数={}",
                task.getInstanceId(), taskId, req.getTargetId(), req.getPosition(), pending.size() + 1);
    }

    // ================================================================ 抄送

    @Transactional(rollbackFor = Exception.class)
    public void cc(Long instanceId, List<Long> accountIds, ApprovalActionRequest req) {
        ApprInstance inst = engine.require(instanceId);
        if (accountIds == null || accountIds.isEmpty()) {
            return;
        }
        for (Long id : accountIds) {
            ApprTask t = new ApprTask();
            t.setInstanceId(inst.getId());
            t.setStepSeq(inst.getCurrentStep() == null ? 0 : inst.getCurrentStep());
            t.setStepName("抄送");
            t.setNodeSeq(0);
            t.setNodeName("抄送");
            t.setApproverId(id);
            t.setApproverName("");
            t.setApproverSource("USER");
            t.setTaskKind("CC");
            // 抄送不阻塞流程，直接落成「已跳过」，只是留一条可见记录
            t.setStatus(TaskStatus.SKIPPED.getCode());
            t.setApproveMode(ApproveMode.ANY.name());
            t.setSeqInNode(0);
            t.setOpinion("");
            taskMapper.insert(t);
        }
        engine.logAction(instanceId, null, inst.getCurrentStep(), req.getOperatorId(),
                req.getOperatorName(), ActionType.CC, null, null, req.getNote());
    }

    // ================================================================ 委托

    public List<ApprDelegate> delegates(Long ownerId) {
        return delegateMapper.selectList(Wrappers.<ApprDelegate>lambdaQuery()
                .eq(ApprDelegate::getOwnerId, ownerId)
                .orderByDesc(ApprDelegate::getCreatedAt));
    }

    @Override
    public List<ApprDelegate> allDelegates() {
        return delegateMapper.selectList(Wrappers.<ApprDelegate>lambdaQuery()
                .orderByDesc(ApprDelegate::getCreatedAt));
    }

    @Override
    public void deleteDelegate(Long id) {
        delegateMapper.deleteById(id);
    }


    /**
     * 登记委托（部门负责人请假期间代审，或管理端配转签）。
     * <p>
     * 幂等键：管理端传 id 时按 id 更新；业务回调未传 id 时按 ownerId + remark 幂等，
     * 重复回调只更新时间段与被委托人，不再插新记录。
     * <p>
     * 唯一性：同一 owner + 相同业务维度（bizType、appCode，空也算一类）+ 启用状态下，
     * 时间段不得重叠——否则派单时同一层级会命中多笔，产生歧义。
     */
    @Transactional(rollbackFor = Exception.class)
    public ApprDelegate upsertDelegate(ApprDelegate d) {
        if (d.getOwnerId() == null || d.getDelegateId() == null) {
            throw new BizException(SettingsErrorCode.APPROVAL_STEP_INVALID, "委托人与被委托人不能为空");
        }
        if (d.getStartTime() == null || d.getEndTime() == null || d.getEndTime().isBefore(d.getStartTime())) {
            throw new BizException(SettingsErrorCode.APPROVAL_STEP_INVALID, "委托时间段不合法");
        }
        d.setEnabled(d.getEnabled() == null ? 1 : d.getEnabled());
        d.setBizType(blankToNull(d.getBizType()));
        d.setAppCode(blankToNull(d.getAppCode()));
        // 应用 + 类型同时指定时，类型必须属于该应用：防止「先选类型再换应用」或「换应用后类型没清」留下错配。
        // 只选类型不选应用（PC 端「按审批类型」独立维度，优先级高于应用）保持原样放行，不破坏三级匹配。
        if (d.getBizType() != null && d.getAppCode() != null) {
            BizScene scene = sceneMapper.selectOne(Wrappers.<BizScene>lambdaQuery()
                    .eq(BizScene::getBizType, d.getBizType()).last("limit 1"));
            String sceneApp = scene == null ? null : blankToNull(scene.getAppCode());
            if (sceneApp == null || !sceneApp.equals(d.getAppCode())) {
                throw new BizException(SettingsErrorCode.APPROVAL_DELEGATE_BIZ_APP_MISMATCH,
                        "审批类型「" + d.getBizType() + "」不属于所选应用");
            }
        }
        String remark = d.getRemark() == null ? "" : d.getRemark().trim();

        ApprDelegate exist;
        if (d.getId() != null) {
            exist = delegateMapper.selectById(d.getId());
            if (exist == null) {
                throw new BizException(SettingsErrorCode.APPROVAL_STEP_INVALID, "委托记录不存在");
            }
        } else {
            exist = remark.isEmpty() ? null : delegateMapper.selectOne(
                    Wrappers.<ApprDelegate>lambdaQuery()
                            .eq(ApprDelegate::getOwnerId, d.getOwnerId())
                            .eq(ApprDelegate::getRemark, remark)
                            .last("limit 1"));
        }

        // 启用的委托才参与派单，才需要防重叠；停用配置允许任意重叠
        if (Integer.valueOf(1).equals(d.getEnabled())) {
            // 先按时间重叠粗筛（含 owner + 启用 + 排除自身），再在内存按维度精确比对
            Long excludeId = exist == null ? null : exist.getId();
            List<ApprDelegate> overlap = delegateMapper.selectList(Wrappers.<ApprDelegate>lambdaQuery()
                    .eq(ApprDelegate::getOwnerId, d.getOwnerId())
                    .eq(ApprDelegate::getEnabled, 1)
                    .ne(excludeId != null, ApprDelegate::getId, excludeId)
                    .le(ApprDelegate::getStartTime, d.getEndTime())
                    .ge(ApprDelegate::getEndTime, d.getStartTime()));
            for (ApprDelegate o : overlap) {
                if (sameDimension(o, d)) {
                    throw new BizException(SettingsErrorCode.APPROVAL_DELEGATE_OVERLAP,
                            "同一委托人在该维度（业务类型/应用）下已有时间重叠的转签配置");
                }
            }
        }

        if (exist == null) {
            d.setId(null);
            delegateMapper.insert(d);
        } else {
            d.setId(exist.getId());
            delegateMapper.updateById(d);
        }
        return d;
    }

    /** 两条委托是否属于同一匹配维度；空 bizType / 空 appCode 各算一类。 */
    private boolean sameDimension(ApprDelegate a, ApprDelegate b) {
        return java.util.Objects.equals(blankToNull(a.getBizType()), blankToNull(b.getBizType()))
                && java.util.Objects.equals(blankToNull(a.getAppCode()), blankToNull(b.getAppCode()));
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }


    // ================================================================ 工具

    private ApprTask requirePending(Long taskId, Long operatorId) {
        ApprTask task = engine.requireTask(taskId);
        if (!TaskStatus.PENDING.getCode().equals(task.getStatus())) {
            throw new BizException(SettingsErrorCode.APPROVAL_TASK_DONE);
        }
        if (!task.getApproverId().equals(operatorId)) {
            throw new BizException(SettingsErrorCode.APPROVAL_TASK_NOT_MINE);
        }
        ApprInstance inst = engine.require(task.getInstanceId());
        if (!InstanceStatus.RUNNING.getCode().equals(inst.getStatus())) {
            throw new BizException(SettingsErrorCode.APPROVAL_INSTANCE_FINISHED);
        }
        return task;
    }

    private ApprTask copyTask(ApprTask src) {
        ApprTask t = new ApprTask();
        t.setInstanceId(src.getInstanceId());
        t.setStepSeq(src.getStepSeq());
        t.setStepName(src.getStepName());
        t.setNodeId(src.getNodeId());
        t.setNodeSeq(src.getNodeSeq());
        t.setNodeName(src.getNodeName());
        t.setApproveMode(src.getApproveMode());
        t.setSeqInNode(src.getSeqInNode());
        t.setTaskKind("APPROVE");
        t.setStatus(TaskStatus.PENDING.getCode());
        t.setOpinion("");
        return t;
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
