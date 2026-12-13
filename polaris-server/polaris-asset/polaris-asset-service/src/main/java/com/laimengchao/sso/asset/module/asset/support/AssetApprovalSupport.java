package com.laimengchao.sso.asset.module.asset.support;

import com.laimengchao.sso.asset.common.EmbedPointService;
import com.laimengchao.sso.asset.common.AssetErrorCode;
import com.laimengchao.sso.client.api.AccountApi;
import com.laimengchao.sso.client.dto.AccountUser;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceResponse;
import com.laimengchao.sso.settings.client.dto.ApprovalStartRequest;
import com.laimengchao.sso.settings.client.dto.R;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** 资产中心审批发起与信息查询：bizType 必须以 asset. 开头，settings 据此路由跨机回调。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssetApprovalSupport {

    public static final String BIZ_USE = "asset.use.approve";
    public static final String BIZ_DISPOSE = "asset.dispose.approve";
    public static final String BIZ_CHECK = "asset.check.approve";
    public static final String BIZ_DEPRECIATION = "asset.depreciation.approve";

    private final ApprovalApi approvalApi;
    private final EmbedPointService embedPointService;
    private final AccountApi accountApi;

    @Value("${asset.internal-base-url:http://127.0.0.1:9018}")
    private String internalBaseUrl;

    public boolean enabled() {
        return embedPointService.approvalEnabled();
    }

    public String callbackUrl() {
        return internalBaseUrl + "/internal/asset/approval-callback";
    }

    public ApprovalInstanceResponse launch(Supplier<ApprovalStartRequest> supplier) {
        ApprovalStartRequest dto = supplier.get();
        try {
            R<ApprovalInstanceResponse> resp = approvalApi.start(dto);
            if (resp == null || !resp.ok() || resp.getData() == null || resp.getData().getId() == null) {
                throw new BizException(AssetErrorCode.APPROVAL_START_FAILED, messageOf(resp));
            }
            return resp.getData();
        } catch (BizException e) {
            ApprovalInstanceResponse recovered = recover(dto);
            if (recovered != null) return recovered;
            throw e;
        } catch (Exception e) {
            log.error("发起资产中心审批失败 bizType={} bizId={}", dto.getBizType(), dto.getBizId(), e);
            ApprovalInstanceResponse recovered = recover(dto);
            if (recovered != null) return recovered;
            throw new BizException(AssetErrorCode.APPROVAL_START_FAILED);
        }
    }

    /** 查最新实例；多档模板取雪花 ID 最大者。 */
    public ApprovalInstanceResponse latest(String bizId, String... bizTypes) {
        ApprovalInstanceResponse found = null;
        for (String bizType : bizTypes) {
            try {
                R<ApprovalInstanceResponse> resp = approvalApi.latest(bizType, bizId);
                ApprovalInstanceResponse inst = resp != null && resp.ok() ? resp.getData() : null;
                if (inst != null && inst.getId() != null && (found == null || inst.getId() > found.getId())) found = inst;
            } catch (Exception e) {
                log.warn("查询审批实例失败 bizType={} bizId={}：{}", bizType, bizId, e.getMessage());
            }
        }
        return found;
    }

    public boolean hasRunning(String bizId, String... bizTypes) {
        ApprovalInstanceResponse inst = latest(bizId, bizTypes);
        return inst != null && inst.getId() != null && Integer.valueOf(0).equals(inst.getStatus());
    }

    /** 审批信息 VO：雪花 ID String 化。 */
    public Map<String, Object> toVO(ApprovalInstanceResponse inst) {
        if (inst == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("instanceId", String.valueOf(inst.getId()));
        out.put("bizType", inst.getBizType());
        out.put("bizNo", inst.getBizNo());
        out.put("title", inst.getTitle());
        out.put("status", inst.getStatus());
        out.put("statusName", inst.getStatusName());
        out.put("applicantName", inst.getApplicantName());
        out.put("createdAt", inst.getCreatedAt() == null ? null : inst.getCreatedAt().toString());
        out.put("finishedAt", inst.getFinishedAt() == null ? null : inst.getFinishedAt().toString());
        return out;
    }

    /** 申请人展示名：优先账号昵称（姓名），失败回退登录名；禁止把登录名当姓名写进业务单。 */
    public String applicantName() {
        Long accountId = com.laimengchao.sso.utils.AccountContext.getAccountId();
        String username = com.laimengchao.sso.utils.AccountContext.getUsername();
        if (accountId == null) return username;
        try {
            var resp = accountApi.principal(accountId, null);
            AccountUser user = resp != null && resp.ok() ? resp.getData() : null;
            if (user != null && user.getNickname() != null && !user.getNickname().isBlank()) {
                return user.getNickname();
            }
        } catch (Exception e) {
            log.warn("读取申请人姓名失败 accountId={}，回退登录名：{}", accountId, e.getMessage());
        }
        return username;
    }

    public ApprovalStartRequest baseDTO(String bizType, String bizId, String bizNo, String title, String dept) {
        Long applicantId = com.laimengchao.sso.utils.AccountContext.getAccountId();
        if (applicantId == null) {
            throw new BizException(com.laimengchao.sso.common.ErrorCode.UNAUTHORIZED,
                    "无法获取当前登录人，请重新登录后再提交审批");
        }
        ApprovalStartRequest dto = new ApprovalStartRequest();
        dto.setBizType(bizType);
        dto.setBizId(bizId);
        dto.setBizIdKind("DOC");
        dto.setBizNo(bizNo);
        dto.setTitle(title);
        dto.setSubjectId(bizId);
        dto.setApplicantId(applicantId);
        dto.setApplicantName(applicantName());
        dto.setCallbackUrl(callbackUrl());
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("no", bizNo);
        form.put("dept", dept == null ? "" : dept);
        dto.setFormData(form);
        return dto;
    }

    private ApprovalInstanceResponse recover(ApprovalStartRequest dto) {
        try {
            R<ApprovalInstanceResponse> latest = approvalApi.latest(dto.getBizType(), dto.getBizId());
            if (latest != null && latest.ok() && latest.getData() != null && latest.getData().getId() != null
                    && Integer.valueOf(0).equals(latest.getData().getStatus())) {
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
