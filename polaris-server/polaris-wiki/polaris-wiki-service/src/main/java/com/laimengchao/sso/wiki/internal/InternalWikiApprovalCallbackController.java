package com.laimengchao.sso.wiki.internal;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.service.WikiArticleService;
import com.laimengchao.sso.wiki.module.wiki.support.WikiApprovalInfoSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 审批中心终审回调（X-Internal-Token 准入）：重复投递按业务状态幂等返回 200。 */
@Slf4j
@RestController
@RequestMapping("/internal/wiki")
@RequiredArgsConstructor
public class InternalWikiApprovalCallbackController {

    private final WikiArticleService articleService;

    @PostMapping("/approval-callback")
    public ResponseEntity<R<Void>> callback(@RequestBody WikiRequests.ApprovalCallbackRequest req) {
        return handle(req);
    }

    @PostMapping("/approvals/{instanceId}/callback")
    public ResponseEntity<R<Void>> callbackByInstance(@PathVariable("instanceId") String instanceId,
                                                      @RequestBody(required = false) WikiRequests.ApprovalCallbackRequest req) {
        WikiRequests.ApprovalCallbackRequest body = req == null ? new WikiRequests.ApprovalCallbackRequest() : req;
        if (body.getInstanceId() == null || body.getInstanceId().isBlank()) {
            body.setInstanceId(instanceId);
        }
        return handle(body);
    }

    private ResponseEntity<R<Void>> handle(WikiRequests.ApprovalCallbackRequest req) {
        if (req == null) {
            return ResponseEntity.ok(R.ok());
        }
        log.info("收到知识审批终审回调 instance={} bizType={} bizId={} result={}",
                req.getInstanceId(), req.getBizType(), req.getBizId(), req.getResult());
        String bizType = req.getBizType();
        if (bizType == null || bizType.isBlank()
                || (!WikiApprovalInfoSupport.BIZ_PUBLISH.equals(bizType)
                && !WikiApprovalInfoSupport.BIZ_OFFLINE.equals(bizType))) {
            log.warn("知识审批回调 bizType 未识别：{}", bizType);
            return ResponseEntity.ok(R.ok());
        }
        try {
            articleService.handleApprovalResult(req.getBizId(), bizType, req.getApproved(), req.getResult());
            return ResponseEntity.ok(R.ok());
        } catch (Exception e) {
            log.error("处理知识审批回调失败 instance={} bizId={}", req.getInstanceId(), req.getBizId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(R.fail(5000, "回调处理失败"));
        }
    }
}
