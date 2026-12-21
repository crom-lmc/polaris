package com.laimengchao.sso.file.module.file.service.impl;

import com.laimengchao.sso.file.module.file.entity.FileObject;
import com.laimengchao.sso.file.module.file.service.FileService;
import com.laimengchao.sso.file.module.file.service.SignUrlService;
import com.laimengchao.sso.file.module.file.service.AttachmentSettingService;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.file.common.FileErrorCode;
import com.laimengchao.sso.file.config.FileProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 临时访问 URL 的 HMAC 签名。签名串 = id:purpose:expiresAt，防止篡改文件 ID 与有效期。
 * 公开文件与私有文件共用同一套签名，区别只在控制器是否额外要求登录态。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SignUrlServiceImpl implements SignUrlService {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final FileProperties props;
    private final AttachmentSettingService settings;
    // FileServiceImpl 依赖 SignUrlService，直接注入 FileService 会构造期循环依赖；
    // 用 ObjectProvider 延迟到调用时取，避免启动失败。
    private final ObjectProvider<FileService> fileServiceProvider;

    /** 生成签名 URL 与过期时间（epoch 秒）。 */
    public String[] sign(String fileId, String purpose, Long expiresSeconds) {
        // 未显式指定时取“附件设置”里的私有签名有效期，缺省回落配置文件
        long defaultTtl = settings.integer(AttachmentSettingServiceImpl.SIGN_TTL_SECONDS,
                (int) props.getSignTtlSeconds());
        long ttl = expiresSeconds == null || expiresSeconds <= 0
                ? defaultTtl
                : Math.min(expiresSeconds, props.getSignTtlMaxSeconds());
        long expiresAt = System.currentTimeMillis() / 1000 + ttl;
        String signature = hmac(fileId + ":" + purpose + ":" + expiresAt);
        String base = props.getPublicBaseUrl() == null || props.getPublicBaseUrl().isBlank()
                ? "" : props.getPublicBaseUrl();
        String path = "/api/file/" + ("DOWNLOAD".equals(purpose) ? "secure/download" : "public/view");
        // 下载 APK 时把文件名拼到 path 末段，让浏览器按 URL 末段命名成 .apk。
        // 部分 Android 系统浏览器忽略 Content-Disposition 的 filename，只认 URL 最后一段；
        // 签名串只含 id:purpose:expires，不含 path，故追加文件名不影响验签。
        if ("DOWNLOAD".equals(purpose)) {
            String apkPath = apkDownloadPath(fileId, path);
            if (apkPath != null) {
                path = apkPath;
            }
        }
        // HMAC 结果已是 URL-safe base64（无 + / =），可直接作为查询参数，无需二次编码
        String url = base + path + "?id=" + fileId + "&expires=" + expiresAt + "&purpose=" + purpose
                + "&sign=" + signature;
        return new String[]{url, String.valueOf(expiresAt)};
    }

    /**
     * APK 下载链接在 path 末段补上文件名（如 polaris-v1.0.3.apk），让忽略 Content-Disposition
     * 的 Android 系统浏览器按 URL 末段命名。非 APK、无元数据、取文件名异常时返回 null 保持原路径。
     */
    private String apkDownloadPath(String fileId, String basePath) {
        try {
            FileService fileService = fileServiceProvider.getIfAvailable();
            if (fileService == null) {
                return null;
            }
            FileObject obj = fileService.meta(fileId);
            if (obj == null || obj.getOriginalName() == null || !obj.getOriginalName().toLowerCase().endsWith(".apk")) {
                return null;
            }
            // 只保留文件名，做 URL 编码避免中文/空格破坏链接；path 段用 %20 表示空格
            String name = obj.getOriginalName().replace('\\', '/');
            int slash = name.lastIndexOf('/');
            if (slash >= 0) {
                name = name.substring(slash + 1);
            }
            String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
            return basePath + "/" + encoded;
        } catch (Exception e) {
            // 文件名仅影响浏览器默认保存名，取不到时降级为原路径，不能让签名失败
            log.warn("拼接 APK 下载文件名失败，使用默认路径：fileId={} {}", fileId, e.getMessage());
            return null;
        }
    }

    /** 校验签名；过期或签名不符抛 403。 */
    public void verify(String fileId, String purpose, long expiresAt, String signature) {
        if (expiresAt < System.currentTimeMillis() / 1000) {
            // 过期访问属可预期拒绝，不打印签名原文
            log.warn("文件访问链接已过期：fileId={} purpose={} expiresAt={}", fileId, purpose, expiresAt);
            throw new BizException(FileErrorCode.SIGN_INVALID, "访问链接已过期");
        }
        String expected = hmac(fileId + ":" + purpose + ":" + expiresAt);
        if (signature == null || !constantEquals(expected, signature)) {
            // 签名不符可能是篡改/越权，留痕 fileId 与 purpose（不记录签名串本身）
            log.warn("文件访问签名校验失败：fileId={} purpose={}", fileId, purpose);
            throw new BizException(FileErrorCode.SIGN_INVALID);
        }
    }

    private String hmac(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(props.getSignSecret().getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception e) {
            // 签名密钥/算法异常导致全站文件访问不可用，属致命失败（不打印密钥）
            log.error("计算文件访问签名失败：purpose 校验中断，请检查签名密钥配置", e);
            throw new IllegalStateException("计算文件访问签名失败", e);
        }
    }

    private boolean constantEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
