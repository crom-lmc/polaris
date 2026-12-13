package com.laimengchao.sso.asset.internal;

import com.laimengchao.sso.asset.module.asset.dto.ApprovalCallbackRequest;
import com.laimengchao.sso.asset.module.asset.support.AssetApprovalSupport;
import com.laimengchao.sso.asset.module.asset.support.AssetTodoSupport;
import com.laimengchao.sso.asset.module.asset.service.AssetService;
import com.laimengchao.sso.asset.module.asset.service.AssetDisposeService;
import com.laimengchao.sso.asset.module.asset.service.AssetCheckService;
import com.laimengchao.sso.asset.module.asset.service.AssetDepreciationService;
import com.laimengchao.sso.common.R;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 审批中心终审回调：未识别/已处理返回 200，真异常返回 5xx 触发 settings 退避重试。 */
@Slf4j
@RestController
@RequestMapping("/internal/asset")
@RequiredArgsConstructor
public class InternalApprovalCallbackController {

    private final AssetService service;
    private final AssetDisposeService disposeService;
    private final AssetCheckService checkService;
    private final AssetDepreciationService depreciationService;
    private final AssetTodoSupport todoSupport;

    @PostMapping("/approval-callback")
    public ResponseEntity<R<Void>> callback(@RequestBody ApprovalCallbackRequest req) {
        return handle(req);
    }

    @PostMapping("/approvals/{instanceId}/callback")
    public ResponseEntity<R<Void>> callbackByInstance(@PathVariable("instanceId") String instanceId,
                                                      @RequestBody(required = false) ApprovalCallbackRequest req) {
        ApprovalCallbackRequest body = req == null ? new ApprovalCallbackRequest() : req;
        if ((body.getInstanceId() == null || body.getInstanceId().isBlank()) && instanceId != null) {
            body.setInstanceId(instanceId);
        }
        return handle(body);
    }

    private ResponseEntity<R<Void>> handle(ApprovalCallbackRequest req) {
        if (req == null || req.getBizType() == null || !req.getBizType().startsWith("asset.")) {
            log.warn("资产中心审批回调 bizType 未识别：{}", req == null ? null : req.getBizType());
            return ResponseEntity.ok(R.ok());
        }
        if (req.getBizId() == null || req.getBizId().isBlank()) {
            log.warn("资产中心审批回调缺 bizId：{}", req);
            return ResponseEntity.ok(R.ok());
        }
        try {
            boolean pass = Boolean.TRUE.equals(req.getApproved()) || Integer.valueOf(1).equals(req.getResult());
            if (AssetApprovalSupport.BIZ_USE.equals(req.getBizType())) {
                service.handleApprovalResult(req.getBizId(), pass, req.getResult());
            } else if (AssetApprovalSupport.BIZ_DISPOSE.equals(req.getBizType())) {
                disposeService.handleApprovalResult(req.getBizId(), pass, req.getResult());
            } else if (AssetApprovalSupport.BIZ_CHECK.equals(req.getBizType())) {
                checkService.handleApprovalResult(req.getBizId(), pass, req.getResult());
            } else if (AssetApprovalSupport.BIZ_DEPRECIATION.equals(req.getBizType())) {
                depreciationService.handleApprovalResult(req.getBizId(), pass, req.getResult());
            } else {
                log.warn("资产中心审批回调 bizType 未处理：{}", req.getBizType());
            }
            // 终审（通过/驳回/撤回）统一关闭三类单据业务待办，bizId 即业务单据ID
            String todoBizType = AssetTodoSupport.todoBizTypeOfApproval(req.getBizType());
            if (todoBizType != null) {
                todoSupport.handled(todoBizType, req.getBizId());
            }
            return ResponseEntity.ok(R.ok());
        } catch (Exception e) {
            log.error("处理资产中心审批回调失败 instance={} bizId={}", req.getInstanceId(), req.getBizId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(R.fail(5000, "回调处理失败"));
        }
    }
}
