package com.laimengchao.sso.service.module.service.support;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.file.client.dto.FileAliasRequest;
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
    /** 富文本正文插图：SQL181 的 PUBLIC 策略，注册稳定别名后长期匿名可读。 */
    public static final String INLINE_BIZ_TYPE = "service_inline_image";
    /** 复用论坛 legacy 稳定直链路：网关 forum-file-legacy 路由 + file-service 端点均已生产验证。 */
    public static final String INLINE_URL_PREFIX = "/api/forum/media/file";
    private static final String INLINE_SOURCE_APP = "service";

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

    /**
     * 富文本正文插图上传：以 PUBLIC 策略落文件服务，再注册稳定别名，
     * 返回不依赖登录/过期时间的长期直链（写入 HTML 后编辑期与展示期都可匿名加载）。
     */
    public String uploadInline(ServiceRequests.UploadBodyRequest body) {
        if (body == null || body.getContent() == null || body.getContent().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "图片内容不能为空");
        }
        // 插图是 PUBLIC 长期匿名可读的，必须在服务台侧就限制为图片且控制体积，避免被当公共图床滥用。
        String contentType = body.getContentType() == null ? "" : body.getContentType().trim().toLowerCase(java.util.Locale.ROOT);
        if (!contentType.startsWith("image/")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "正文插图仅支持图片格式");
        }
        long bytes = (long) body.getContent().length() * 3 / 4;
        if (bytes > 10L * 1024 * 1024) {
            throw new BizException(ErrorCode.PARAM_ERROR, "正文插图不能超过 10MB");
        }
        FileUploadRequest req = new FileUploadRequest();
        req.setBizType(INLINE_BIZ_TYPE);
        req.setVisibility("PUBLIC");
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
        // 稳定路径由 fileId 确定性生成，注册别名与返回给前端的 URL 必须是同一串。
        String url = inlineUrl(id, body.getOriginalName());
        try {
            FileAliasRequest alias = new FileAliasRequest();
            alias.setOldPath(url);
            alias.setFileId(id);
            alias.setSourceApp(INLINE_SOURCE_APP);
            var aliasResp = fileApi.registerAlias(alias);
            if (aliasResp == null || !aliasResp.ok()) {
                throw new IllegalStateException(aliasResp == null ? "别名无响应" : aliasResp.getMessage());
            }
        } catch (Exception e) {
            // 插图注册失败会变成裂图：清理刚上传的文件，不降级返回签名 URL。
            try { fileApi.delete(id); } catch (Exception ignore) { log.warn("清理插图孤儿文件失败 fileId={}", id); }
            throw new BizException(ServiceErrorCode.ATTACHMENT_UPLOAD_FAILED);
        }
        return url;
    }

    /** 由 fileId 确定性生成正文插图稳定路径，与 file-service 别名解析逐字一致。 */
    private String inlineUrl(String fileId, String originalName) {
        String ext = "";
        if (originalName != null) {
            int dot = originalName.lastIndexOf('.');
            if (dot > 0 && dot < originalName.length() - 1) {
                ext = originalName.substring(dot + 1).toLowerCase(java.util.Locale.ROOT)
                        .replaceAll("[^a-z0-9]", "");
            }
        }
        return INLINE_URL_PREFIX + "/" + fileId + (ext.isEmpty() ? "" : "." + ext);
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
