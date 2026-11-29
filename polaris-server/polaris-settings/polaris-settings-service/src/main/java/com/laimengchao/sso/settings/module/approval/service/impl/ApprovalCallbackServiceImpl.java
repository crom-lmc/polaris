package com.laimengchao.sso.settings.module.approval.service.impl;

import com.laimengchao.sso.settings.module.approval.service.ApprovalCallbackService;
import com.laimengchao.sso.settings.module.approval.service.InternalHttpClient;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laimengchao.sso.settings.module.approval.config.EntityEndpointProperties;
import com.laimengchao.sso.settings.module.approval.constant.InstanceStatus;
import com.laimengchao.sso.settings.module.approval.entity.ApprCallback;
import com.laimengchao.sso.settings.module.approval.entity.ApprInstance;
import com.laimengchao.sso.settings.module.approval.mapper.ApprCallbackMapper;
import com.laimengchao.sso.settings.module.approval.mapper.ApprInstanceMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 终审回调：把审批结果送回业务方。
 * <p>
 * <b>为什么是回调而不是让业务方轮询</b>：审批通过后业务要做实事（开户、置状态、停号），
 * 这些动作必须在审批结束的当下触发，轮询会有分钟级延迟，用户点了「通过」却看不到结果。
 * <p>
 * <b>为什么允许失败</b>：这是跨服务调用，回调失败时<b>审批结果依然是有效的</b>（单子确实过了），
 * 不能因为业务方临时不可用就把审批回滚，那会让审批人反复重试。
 * 所以失败落 appr_callback 表，由定时任务退避重试，同时在审批单上标记「业务处理失败」。
 * <p>
 * 代价是<b>最终一致性</b>，因此要求业务方的回调接口必须幂等（按 instanceId 去重），
 * 重试会重复投递。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalCallbackServiceImpl implements ApprovalCallbackService {

    /** 最多重试 8 次，之后人工处理 */
    private static final int MAX_RETRY = 8;

    private final ApprCallbackMapper callbackMapper;
    private final ApprInstanceMapper instanceMapper;
    private final InternalHttpClient http;
    private final ObjectMapper objectMapper;
    private final EntityEndpointProperties entityEndpoints;

    /**
     * 落一条待回调记录，并在事务提交后立即投递一次。
     * <p>
     * 必须在 afterCommit 里发：业务方收到回调会去查审批单状态，
     * 如果这时事务还没提交，它查到的是「进行中」，会误判。
     */
    public void enqueue(ApprInstance inst) {
        ApprCallback cb = new ApprCallback();
        cb.setInstanceId(inst.getId());
        cb.setBizType(inst.getBizType());
        cb.setBizId(inst.getBizId());
        cb.setResult(inst.getStatus());
        cb.setCallbackUrl(inst.getCallbackUrl());
        cb.setPayload(buildPayload(inst));
        cb.setStatus(0);
        cb.setRetryCount(0);
        cb.setNextRetryAt(LocalDateTime.now());
        cb.setLastError("");
        callbackMapper.insert(cb);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch(cb.getId());
                }
            });
        } else {
            dispatch(cb.getId());
        }
    }

    /** 立即投递一次 */
    public void dispatch(Long callbackId) {
        ApprCallback cb = callbackMapper.selectById(callbackId);
        if (cb == null || Integer.valueOf(1).equals(cb.getStatus())) {
            return;
        }
        boolean ok;
        try {
            ok = http.postOk(routableUrl(cb), cb.getPayload());
        } catch (Exception e) {
            ok = false;
            cb.setLastError(trim(e.getMessage()));
        }
        if (ok) {
            cb.setStatus(1);
            cb.setLastError("");
            markInstance(cb.getInstanceId(), 2);
        } else {
            cb.setRetryCount((cb.getRetryCount() == null ? 0 : cb.getRetryCount()) + 1);
            cb.setStatus(2);
            cb.setNextRetryAt(LocalDateTime.now().plusMinutes(backoffMinutes(cb.getRetryCount())));
            if (cb.getLastError() == null || cb.getLastError().isBlank()) {
                cb.setLastError("业务方未返回成功");
            }
            markInstance(cb.getInstanceId(), 3);
            log.warn("审批回调失败，{} 分钟后重试：instance={} url={}",
                    backoffMinutes(cb.getRetryCount()), cb.getInstanceId(), cb.getCallbackUrl());
        }
        callbackMapper.updateById(cb);
    }

    /** 扫描待重试的回调，退避间隔 1/2/4/8/16/30/30… 分钟（调度入口见 schedule 包的 ApprovalCallbackRetryJob） */
    public void retryFailed() {
        List<ApprCallback> list = callbackMapper.selectList(Wrappers.<ApprCallback>lambdaQuery()
                .eq(ApprCallback::getStatus, 2)
                .lt(ApprCallback::getRetryCount, MAX_RETRY)
                .le(ApprCallback::getNextRetryAt, LocalDateTime.now())
                .orderByAsc(ApprCallback::getNextRetryAt)
                .last("limit 20"));
        if (list.isEmpty()) {
            return;
        }
        log.info("重试审批回调 {} 条", list.size());
        for (ApprCallback cb : list) {
            dispatch(cb.getId());
        }
    }

    /** 人工重试入口（审批中心「重新通知业务方」按钮） */
    public void retryNow(Long instanceId) {
        ApprCallback cb = callbackMapper.selectOne(Wrappers.<ApprCallback>lambdaQuery()
                .eq(ApprCallback::getInstanceId, instanceId)
                .orderByDesc(ApprCallback::getId)
                .last("limit 1"));
        if (cb == null) {
            return;
        }
        cb.setStatus(0);
        cb.setRetryCount(0);
        cb.setNextRetryAt(LocalDateTime.now());
        callbackMapper.updateById(cb);
        dispatch(cb.getId());
    }

    /**
     * 双机拆分兜底：业务方提交审批时写入的 callbackUrl 多为单机时代的回环地址
     * （如 http://127.0.0.1:9015/...），而 settings 与业务方已跨机部署，回环地址必然投递失败。
     * <p>
     * 对回环地址按 bizType 前缀（contract.plan → contract）查审批数据绑定路由表，
     * 换成跨机基址并保留原 path。非回环地址原样返回，避免影响已正确配置的部署。
     * 路由表没配的 appCode 也原样返回，让失败照常走重试，不静默吞掉。
     */
    private String routableUrl(ApprCallback cb) {
        String url = cb.getCallbackUrl();
        if (url == null || url.isBlank() || cb.getBizType() == null) {
            return url;
        }
        String lower = url.toLowerCase();
        if (!lower.startsWith("http://127.0.0.1") && !lower.startsWith("http://localhost")) {
            return url;
        }
        String bizType = cb.getBizType();
        int dot = bizType.indexOf('.');
        String appCode = dot > 0 ? bizType.substring(0, dot) : bizType;
        String base = entityEndpoints.find(appCode);
        if (base == null || base.isBlank()) {
            log.warn("审批回调回环地址无跨机路由，原样投递：appCode={} url={}", appCode, url);
            return url;
        }
        int scheme = url.indexOf("://");
        int path = scheme < 0 ? -1 : url.indexOf('/', scheme + 3);
        String rewritten = path > 0 ? base + url.substring(path) : base;
        log.info("审批回调回环地址已重写为跨机地址：appCode={} {} -> {}", appCode, url, rewritten);
        return rewritten;
    }

    private void markInstance(Long instanceId, int callbackStatus) {
        ApprInstance inst = instanceMapper.selectById(instanceId);
        if (inst != null) {
            inst.setCallbackStatus(callbackStatus);
            instanceMapper.updateById(inst);
        }
    }

    private long backoffMinutes(int retry) {
        long[] steps = {1, 2, 4, 8, 16, 30, 30, 30};
        int i = Math.min(Math.max(retry - 1, 0), steps.length - 1);
        return steps[i];
    }

    private String buildPayload(ApprInstance inst) {
        Map<String, Object> m = new LinkedHashMap<>();
        // 雪花 ID 转字符串，避免前端/业务方 JS 解析丢精度
        m.put("instanceId", String.valueOf(inst.getId()));
        m.put("bizType", inst.getBizType());
        m.put("bizId", inst.getBizId());
        // 业务主体与 bizId 语义显式下发：回调方不再靠 selectById(bizId) 查不到就猜「老单」
        m.put("subjectId", inst.getSubjectId());
        m.put("bizIdKind", inst.getBizIdKind());
        m.put("bizNo", inst.getBizNo());
        m.put("result", inst.getStatus());
        InstanceStatus st = InstanceStatus.of(inst.getStatus());
        m.put("resultName", st == null ? "" : st.getLabel());
        m.put("approved", InstanceStatus.APPROVED.getCode() == (inst.getStatus() == null ? -1 : inst.getStatus()));
        m.put("applicantId", inst.getApplicantId());
        m.put("applicantName", inst.getApplicantName());
        m.put("templateCode", inst.getTemplateCode());
        m.put("formData", readFormData(inst));
        m.put("finishedAt", inst.getFinishedAt() == null ? null : inst.getFinishedAt().toString());
        try {
            return objectMapper.writeValueAsString(m);
        } catch (Exception e) {
            return "{}";
        }
    }

    private Object readFormData(ApprInstance inst) {
        if (inst.getFormData() == null || inst.getFormData().isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(inst.getFormData(), Object.class);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String trim(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 480 ? s.substring(0, 480) : s;
    }
}
