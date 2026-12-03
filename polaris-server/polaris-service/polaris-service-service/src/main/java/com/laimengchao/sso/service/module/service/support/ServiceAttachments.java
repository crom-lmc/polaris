package com.laimengchao.sso.service.module.service.support;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.file.client.dto.FileMeta;
import com.laimengchao.sso.file.client.dto.FileUploadRequest;
import com.laimengchao.sso.file.client.dto.SignUrlRequest;
import com.laimengchao.sso.file.client.dto.SignUrlResult;
import com.laimengchao.sso.service.common.ServiceErrorCode;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
import com.laimengchao.sso.utils.AccountContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 工单附件统一走文件服务：业务表只存 file_id，预览用临时签名 URL。Support 不拆接口。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ServiceAttachments {

    /** 复用 SQL146 已落地的服务台存储策略，避免新增未配置的 biz_type 被文件服务 8102 拒绝。 */
    public static final String BIZ_TYPE = "service_attachment";
    public static final String OWNER_TYPE = "SERVICE_TICKET";

    private final FileApi fileApi;

    /** 上传：base64 走 FileApi.upload，返回 file_id 供业务表落库。 */
    public String upload(ServiceRequests.UploadBodyRequest body) {
        if (body == null || body.getContent() == null || body.getContent().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件内容不能为空");
        }
        FileUploadRequest req = new FileUploadRequest();
        req.setBizType(BIZ_TYPE);
        req.setVisibility("PRIVATE");
        req.setOriginalName(body.getOriginalName());
        req.setContentType(body.getContentType());
        req.setContent(body.getContent());
        req.setOwnerType(OWNER_TYPE);
        Long accountId = AccountContext.getAccountId();
        req.setUploaderId(accountId == null ? 0L : accountId);
        var resp = fileApi.upload(req);
        String id = resp != null && resp.getData() != null ? resp.getData().getId() : null;
        if (id == null || id.isBlank()) {
            throw new BizException(ServiceErrorCode.ATTACHMENT_UPLOAD_FAILED);
        }
        return id;
    }

    /** 逗号分隔 file_ids → 签名预览列表；单个签名失败只跳过，不拖垮整张工单。 */
    public List<ServiceResponses.AttachmentVO> sign(String fileIds) {
        List<ServiceResponses.AttachmentVO> out = new ArrayList<>();
        if (fileIds == null || fileIds.isBlank()) {
            return out;
        }
        SignUrlRequest signReq = new SignUrlRequest();
        signReq.setPurpose("VIEW");
        signReq.setExpiresSeconds(900L);
        for (String raw : fileIds.split(",")) {
            String id = raw == null ? "" : raw.trim();
            if (id.isEmpty()) {
                continue;
            }
            try {
                ServiceResponses.AttachmentVO vo = new ServiceResponses.AttachmentVO();
                vo.setFileId(id);
                var metaResp = fileApi.meta(id);
                FileMeta meta = metaResp != null ? metaResp.getData() : null;
                vo.setName(meta == null || meta.getOriginalName() == null ? id : meta.getOriginalName());
                var signResp = fileApi.sign(id, signReq);
                SignUrlResult signed = signResp != null ? signResp.getData() : null;
                vo.setUrl(signed == null ? null : signed.getUrl());
                out.add(vo);
            } catch (Exception e) {
                log.warn("工单附件签名失败 fileId={}：{}", id, e.getMessage());
            }
        }
        return out;
    }
}
