package com.laimengchao.sso.forum.module.attachment.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.forum.module.attachment.service.AttachmentService;
import com.laimengchao.sso.forum.module.attachment.vo.AttachmentVO;
import com.laimengchao.sso.forum.security.Permit;
import com.laimengchao.sso.common.security.PermissionCodes;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Base64;

@RestController
@RequestMapping("/api/forum/attachments")
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Permit(value = PermissionCodes.FORUM_ATTACHMENT_UPLOAD, app = PermissionCodes.APP_FORUM)
    public R<AttachmentVO> upload(@RequestParam("file") MultipartFile file,
                                         @RequestParam(defaultValue = "ATTACHMENT") String usageType) {
        return R.ok(attachmentService.upload(file, usageType));
    }

    /**
     * App 端附件上传：App 统一请求层走 JSON（base64），不产生 multipart。
     * 这里把 base64 还原成 MultipartFile 后复用同一套 upload 逻辑，与 PC 端共用存储/校验/别名口径。
     */
    @PostMapping("/base64")
    @Permit(value = PermissionCodes.FORUM_ATTACHMENT_UPLOAD, app = PermissionCodes.APP_FORUM)
    public R<AttachmentVO> uploadBase64(@RequestBody(required = false) Base64UploadRequest body) {
        if (body == null || body.getContent() == null || body.getContent().isBlank()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件内容不能为空");
        }
        String name = body.getOriginalName() == null || body.getOriginalName().isBlank()
                ? "attachment" : body.getOriginalName().trim();
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(body.getContent().replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文件内容格式不正确");
        }
        String contentType = body.getContentType() == null ? "application/octet-stream" : body.getContentType();
        MultipartFile file = new ByteArrayMultipartFile("file", name, contentType, bytes);
        String usage = body.getUsageType() == null || body.getUsageType().isBlank() ? "ATTACHMENT" : body.getUsageType();
        return R.ok(attachmentService.upload(file, usage));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> download(@PathVariable long id) {
        return attachmentService.download(id, false);
    }

    @Data
    public static class Base64UploadRequest {
        private String content;
        private String originalName;
        private String contentType;
        private String usageType;
    }

    /** 轻量 MultipartFile：App base64 上传适配，避免引入 spring-test 的 MockMultipartFile。 */
    private static class ByteArrayMultipartFile implements MultipartFile {
        private final String name;
        private final String originalName;
        private final String contentType;
        private final byte[] bytes;

        ByteArrayMultipartFile(String name, String originalName, String contentType, byte[] bytes) {
            this.name = name;
            this.originalName = originalName;
            this.contentType = contentType;
            this.bytes = bytes;
        }

        @Override public String getName() { return name; }
        @Override public String getOriginalFilename() { return originalName; }
        @Override public String getContentType() { return contentType; }
        @Override public boolean isEmpty() { return bytes == null || bytes.length == 0; }
        @Override public long getSize() { return bytes == null ? 0 : bytes.length; }
        @Override public byte[] getBytes() { return bytes == null ? new byte[0] : bytes; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(getBytes()); }
        @Override public void transferTo(java.io.File dest) throws java.io.IOException {
            java.nio.file.Files.write(dest.toPath(), getBytes());
        }
    }
}
