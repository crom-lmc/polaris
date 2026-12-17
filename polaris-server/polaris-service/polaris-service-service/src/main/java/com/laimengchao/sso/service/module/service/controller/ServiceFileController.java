package com.laimengchao.sso.service.module.service.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.service.module.service.dto.ServiceRequests;
import com.laimengchao.sso.service.module.service.dto.ServiceResponses;
import com.laimengchao.sso.service.module.service.service.ServiceTicketService;
import com.laimengchao.sso.service.module.service.support.ServiceAttachments;
import com.laimengchao.sso.service.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 工单附件：上传代理 + 签名预览，文件本体统一由文件服务托管。 */
@RestController
@RequestMapping("/api/service")
@RequiredArgsConstructor
public class ServiceFileController {

    private final ServiceAttachments attachments;
    private final ServiceTicketService ticketService;

    /** 上传代理：base64 走 FileApi，返回 file_id 供工单表单/处理记录落库。
     *  处理过程中申请人或坐席也要能传附件，因此同时放行工单列表/认领/处理权限。 */
    @PostMapping("/files/upload")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_CREATE, PermissionCodes.SERVICE_TICKET_EDIT,
            PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_TICKET_CLAIM,
            PermissionCodes.SERVICE_TICKET_RESOLVE})
    public R<ServiceResponses.AttachmentVO> upload(@RequestBody ServiceRequests.UploadBodyRequest body) {
        String fileId = attachments.upload(body);
        ServiceResponses.AttachmentVO vo = new ServiceResponses.AttachmentVO();
        vo.setFileId(fileId);
        vo.setName(body == null ? "" : body.getOriginalName());
        List<ServiceResponses.AttachmentVO> signed = attachments.sign(fileId);
        if (!signed.isEmpty()) {
            vo.setUrl(signed.get(0).getUrl());
        }
        return R.ok(vo);
    }

    /**
     * 富文本正文插图上传：返回稳定别名直链（非签名 URL），写进问题描述/处理记录 HTML 后长期可读。
     * 权限覆盖建单、编辑与对话发言场景；图片本身 PUBLIC，敏感截图请走工单附件入口。
     */
    @PostMapping("/files/inline-upload")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_CREATE, PermissionCodes.SERVICE_TICKET_EDIT,
            PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_TICKET_CLAIM,
            PermissionCodes.SERVICE_TICKET_RESOLVE})
    public R<ServiceResponses.AttachmentVO> inlineUpload(@RequestBody ServiceRequests.UploadBodyRequest body) {
        String url = attachments.uploadInline(body);
        ServiceResponses.AttachmentVO vo = new ServiceResponses.AttachmentVO();
        vo.setFileId("");
        vo.setName(body == null ? "" : body.getOriginalName());
        vo.setUrl(url);
        return R.ok(vo);
    }

    /** 工单附件预览：按工单持有 file_ids 签发临时 URL，受数据权限约束。 */
    @GetMapping("/tickets/{id}/attachments")
    @Permit(value = {PermissionCodes.SERVICE_TICKET_LIST, PermissionCodes.SERVICE_POOL_LIST,
            PermissionCodes.SERVICE_HANDLE_LIST, PermissionCodes.SERVICE_DETAIL_LIST})
    public R<List<ServiceResponses.AttachmentVO>> attachments(@PathVariable("id") String id) {
        String fileIds = ticketService.attachmentFileIds(id);
        return R.ok(attachments.sign(fileIds));
    }
}
