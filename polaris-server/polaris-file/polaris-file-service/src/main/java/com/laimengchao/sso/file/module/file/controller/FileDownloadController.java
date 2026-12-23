package com.laimengchao.sso.file.module.file.controller;

import com.laimengchao.sso.file.module.file.entity.FileObject;
import com.laimengchao.sso.file.module.file.entity.WatermarkConfig;
import com.laimengchao.sso.file.module.file.service.FileService;
import com.laimengchao.sso.file.module.file.service.SignUrlService;
import com.laimengchao.sso.file.module.file.service.ThumbnailService;
import com.laimengchao.sso.file.module.file.service.WatermarkService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 文件读取通道。鉴权不靠 Spring Security 的全局规则（这里 permitAll），
 * 而靠短时效签名：签名由端内签发，签发动作本身在管理端（登录+权限）或服务间（内部令牌）已完成。
 * <ul>
 *   <li>/api/file/public/view → 内联预览，PUBLIC/PRIVATE 均可，必须持短时效签名；</li>
 *   <li>/api/file/secure/download → 附件下载，PUBLIC/PRIVATE 均可，必须持短时效签名。</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/file")
@RequiredArgsConstructor
public class FileDownloadController {

    private final FileService fileService;
    private final SignUrlService signer;
    private final ThumbnailService thumbnails;
    private final WatermarkService watermarks;

    @GetMapping("/public/view")
    public ResponseEntity<byte[]> view(@RequestParam("id") String id,
                                       @RequestParam("expires") long expires,
                                       @RequestParam("purpose") String purpose,
                                       @RequestParam("sign") String sign,
                                       @RequestParam(value = "w", required = false) Integer width,
                                       HttpServletRequest request) {
        // purpose 必须是 VIEW：防止拿 DOWNLOAD 签名访问内联预览端点
        signer.verify(id, "VIEW", expires, sign);
        FileObject obj = fileService.meta(id);
        if (obj == null) {
            return ResponseEntity.notFound().build();
        }
        // 私有文件允许内联预览：签名由管理端权限校验后签发，本身即授权令牌；
        // 列表/上传返回的 url 也走此端点，若这里拒绝 PRIVATE 会导致管理端“查看”一律 404。
        byte[] bytes = fileService.content(id);
        if (width != null && ThumbnailService.isRasterImage(obj.getContentType())) {
            int w = Math.max(32, Math.min(width, 1200)); // 限幅，避免超大图耗尽内存
            bytes = thumbnails.scale(bytes, w);
        }
        // 预览水印：位图与 SVG 服务端实时叠加；PDF 预览另由前端叠加，Office 在下载端烧录
        String viewType = watermarks.detectFileType(obj);
        if ("IMAGE".equals(viewType) || "SVG".equals(viewType)) {
            WatermarkConfig cfg = watermarks.config(obj.getBizType());
            if (watermarks.applies(cfg, "VIEW", viewType)) {
                String text = watermarks.renderedText(cfg, obj, clientIp(request));
                bytes = "SVG".equals(viewType)
                        ? watermarks.overlaySvg(bytes, cfg, text)
                        : watermarks.overlayImage(bytes, cfg, text);
            }
        }
        return inline(bytes, obj);
    }

    // 兼容两种路径：旧链接 /secure/download；新链接 /secure/download/{fileName}.apk。
    // 文件名只是给浏览器看的保存名片段，验签只依赖 id/purpose/expires/sign，故路径段不参与校验。
    @GetMapping({"/secure/download", "/secure/download/{fileName}"})
    public ResponseEntity<Resource> download(@RequestParam("id") String id,
                                             @RequestParam("expires") long expires,
                                             @RequestParam("purpose") String purpose,
                                             @RequestParam("sign") String sign,
                                             HttpServletRequest request) {
        signer.verify(id, "DOWNLOAD", expires, sign);
        FileObject obj = fileService.meta(id);
        if (obj == null) {
            return ResponseEntity.notFound().build();
        }
        // 无需水印时直接流式返回磁盘资源，避免大文件（APK、视频、压缩包等）整包读入堆与直接内存，
        // 从根源上消除「Cannot reserve ... bytes of direct buffer memory」类 OOM。
        if (!watermarks.needsWatermark(obj, "DOWNLOAD")) {
            return attachment(fileService.contentResource(id), obj);
        }
        byte[] bytes = fileService.content(id);
        // 下载环节水印：图片走 ImageIO、PDF 走 PDFBox；仅当配置把 DOWNLOAD 列入生效环节时叠加。
        // 该端点走签名无登录态，身份用可选参数传入（业务方签名 URL 可附 username/userId），缺省用占位。
        String username = request.getParameter("username");
        String userId = request.getParameter("userId");
        bytes = watermarks.applyForDownload(obj, bytes, "DOWNLOAD", username, userId, clientIp(request));
        return attachment(new ByteArrayResource(bytes), obj);
    }

    /** 取客户端 IP（信任网关的 X-Forwarded-For 首段），供水印变量 {ip} 使用。 */
    private String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private ResponseEntity<byte[]> inline(byte[] bytes, FileObject obj) {
        MediaType type = mediaType(obj.getContentType());
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=600")
                .body(bytes);
    }

    private ResponseEntity<Resource> attachment(Resource body, FileObject obj) {
        String rawName = obj.getOriginalName() == null ? "file" : obj.getOriginalName();
        String name = URLEncoder.encode(rawName, StandardCharsets.UTF_8);
        // filename* 走 RFC 5987（现代浏览器），filename 走 ASCII 兼容（Android 系统浏览器等只认这个）。
        // 两者同时下发，避免浏览器按 URL 末段把 APK 存成 download.bin。
        // filename 里的非 ASCII 字符与引号替换为下划线，防止请求头编码异常；中文名仍由 filename* 正确表达。
        String asciiName = rawName.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + asciiName + "\"; filename*=UTF-8''" + name)
                .body(body);
    }

    private MediaType mediaType(String contentType) {
        try {
            return contentType == null || contentType.isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType);
        } catch (Exception e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
