package com.laimengchao.sso.wiki.module.wiki.support;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.settings.client.dto.R;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/** 知识库审批发起器：业务行先落库提交，再调 launch；响应异常时查 latest 恢复。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WikiApprovalLauncher {

    private final ApprovalApi approvalApi;

    public ApprovalInstanceResponse launch(Supplier<ApprovalStartRequest> supplier) {
        ApprovalStartRequest dto = supplier.get();
        try {
            R<ApprovalInstanceResponse> resp = approvalApi.start(dto);
            if (resp == null || !resp.ok() || resp.getData() == null || resp.getData().getId() == null) {
                throw new BizException(WikiErrorCode.APPROVAL_START_FAILED, messageOf(resp));
            }
            return resp.getData();
        } catch (BizException e) {
            ApprovalInstanceResponse recovered = recover(dto);
            if (recovered != null) {
                return recovered;
            }
            throw e;
        } catch (Exception e) {
            log.error("发起知识库审批失败 bizType={} bizId={}", dto.getBizType(), dto.getBizId(), e);
            ApprovalInstanceResponse recovered = recover(dto);
            if (recovered != null) {
                return recovered;
            }
            throw new BizException(WikiErrorCode.APPROVAL_START_FAILED);
        }
    }

    private ApprovalInstanceResponse recover(ApprovalStartRequest dto) {
        try {
            R<ApprovalInstanceResponse> latest = approvalApi.latest(dto.getBizType(), dto.getBizId());
            if (latest != null && latest.ok() && latest.getData() != null && latest.getData().getId() != null) {
                log.warn("发起审批响应异常但实例已创建：bizType={} bizId={} instance={}",
                        dto.getBizType(), dto.getBizId(), latest.getData().getId());
                return latest.getData();
            }
        } catch (Exception e) {
            log.warn("发起失败后查询 latest 也失败：{}", e.getMessage());
        }
        return null;
    }

    private static String messageOf(R<?> resp) {
        String msg = resp == null || resp.getMessage() == null ? "" : resp.getMessage();
        return msg.isBlank() ? "发起审批失败，请稍后重试" : msg;
    }
}
