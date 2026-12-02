package com.laimengchao.sso.wiki.module.wiki.support;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.file.client.dto.FileMeta;
import com.laimengchao.sso.file.client.dto.FileUploadRequest;
import com.laimengchao.sso.file.client.dto.SignUrlRequest;
import com.laimengchao.sso.file.client.dto.SignUrlResult;
import com.laimengchao.sso.utils.AccountContext;
import com.laimengchao.sso.wiki.common.WikiErrorCode;
import com.laimengchao.sso.wiki.module.wiki.dto.WikiRequests;
import com.laimengchao.sso.wiki.module.wiki.vo.WikiVOs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 附件统一走文件服务：业务表只存 file_id，预览用临时签名 URL。Support 不拆接口。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WikiAttachments {

    public static final String BIZ_TYPE = "wiki_attachment";
    public static final String OWNER_TYPE = "WIKI_ARTICLE";

    private final FileApi fileApi;

    public String upload(WikiRequests.UploadBodyRequest body) {
        if (body == null || body.getContent() == null || body.getContent().isBlank()) {
            throw new BizException(WikiErrorCode.ATTACHMENT_UPLOAD_FAILED, "文件内容不能为空");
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
            throw new BizException(WikiErrorCode.ATTACHMENT_UPLOAD_FAILED);
        }
        return id;
    }

    /** 附件下载：签发 DOWNLOAD 用途临时链接，文件服务响应自带 Content-Disposition。 */
    public WikiVOs.AttachmentVO signDownload(String fileId) {
        SignUrlRequest req = new SignUrlRequest();
        req.setPurpose("DOWNLOAD");
        req.setExpiresSeconds(300L);
        WikiVOs.AttachmentVO vo = new WikiVOs.AttachmentVO();
        vo.setFileId(fileId);
        try {
            var metaResp = fileApi.meta(fileId);
            FileMeta meta = metaResp != null ? metaResp.getData() : null;
            vo.setName(meta == null || meta.getOriginalName() == null ? fileId : meta.getOriginalName());
            var signResp = fileApi.sign(fileId, req);
            SignUrlResult signed = signResp != null ? signResp.getData() : null;
            vo.setUrl(signed == null ? null : signed.getUrl());
        } catch (Exception e) {
            log.warn("知识附件下载签名失败 fileId={}：{}", fileId, e.getMessage());
            throw new BizException(WikiErrorCode.DOWNLOAD_FAILED);
        }
        if (vo.getUrl() == null || vo.getUrl().isBlank()) {
            throw new BizException(WikiErrorCode.DOWNLOAD_FAILED);
        }
        return vo;
    }

    /** 逗号分隔 file_ids → 签名预览列表；单个签名失败只跳过，不拖垮整篇知识。 */
    public List<WikiVOs.AttachmentVO> sign(String fileIds) {
        List<WikiVOs.AttachmentVO> out = new ArrayList<>();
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
                WikiVOs.AttachmentVO vo = new WikiVOs.AttachmentVO();
                vo.setFileId(id);
                var metaResp = fileApi.meta(id);
                FileMeta meta = metaResp != null ? metaResp.getData() : null;
                vo.setName(meta == null || meta.getOriginalName() == null ? id : meta.getOriginalName());
                var signResp = fileApi.sign(id, signReq);
                SignUrlResult signed = signResp != null ? signResp.getData() : null;
                vo.setUrl(signed == null ? null : signed.getUrl());
                out.add(vo);
            } catch (Exception e) {
                log.warn("知识附件签名失败 fileId={}：{}", id, e.getMessage());
            }
        }
        return out;
    }
}
