package com.laimengchao.sso.wiki.module.wiki.support;

import com.laimengchao.sso.settings.client.api.ApprovalApi;
import com.laimengchao.sso.settings.client.dto.ApprovalInstanceDTO;
import com.laimengchao.sso.settings.client.dto.R;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** 审批信息反查：按 bizType+bizId 查最新实例，多模板取雪花 ID 最大；未发起返回 null。 */
@Component
@RequiredArgsConstructor
public class WikiApprovalInfoSupport {

    public static final String BIZ_PUBLISH = "wiki.article.publish";
    public static final String BIZ_OFFLINE = "wiki.article.offline";

    private final ApprovalApi approvalApi;

    public ApprovalInstanceDTO latest(String bizId, String... bizTypes) {
        ApprovalInstanceDTO found = null;
        for (String bizType : bizTypes) {
            R<ApprovalInstanceDTO> resp = approvalApi.latest(bizType, bizId);
            ApprovalInstanceDTO inst = resp != null && resp.ok() ? resp.getData() : null;
            if (inst != null && inst.getId() != null
                    && (found == null || inst.getId() > found.getId())) {
                found = inst;
            }
        }
        return found;
    }

    public WikiVOs.ApprovalInfoVO toVO(ApprovalInstanceDTO inst) {
        if (inst == null) {
            return null;
        }
        WikiVOs.ApprovalInfoVO vo = new WikiVOs.ApprovalInfoVO();
        vo.setInstanceId(String.valueOf(inst.getId()));
        vo.setBizType(inst.getBizType());
        vo.setBizNo(inst.getBizNo());
        vo.setTitle(inst.getTitle());
        vo.setStatus(inst.getStatus());
        vo.setStatusName(inst.getStatusName());
        vo.setApplicantName(inst.getApplicantName());
        vo.setCreatedAt(fmt(inst.getCreatedAt()));
        vo.setFinishedAt(fmt(inst.getFinishedAt()));
        return vo;
    }

    private static String fmt(LocalDateTime t) {
        return t == null ? null : t.toString();
    }
}
