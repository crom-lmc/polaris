package com.laimengchao.sso.file.client.api;

import com.laimengchao.sso.file.client.config.FileFeignConfig;
import com.laimengchao.sso.file.client.dto.FileAliasRequest;
import com.laimengchao.sso.file.client.dto.FileMeta;
import com.laimengchao.sso.file.client.dto.FileUploadRequest;
import com.laimengchao.sso.file.client.dto.R;
import com.laimengchao.sso.file.client.dto.SignUrlRequest;
import com.laimengchao.sso.file.client.dto.SignUrlResult;
import com.laimengchao.sso.file.client.dto.WatermarkContentRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 统一文件服务的服务间 API（CMS/EHR/forum/openapi 等跨服存取文件统一收敛到这里）。
 * 走 {@code /internal/files/**}（不经网关），由 {@link FileFeignConfig} 注入 X-Internal-Token 与超时。
 * <p>
 * 浏览器/第三方对文件的查看与下载不经过本契约——公开文件走 file-service 的公开签名直链，
 * 私有文件走其鉴权下载接口，避免把文件字节回传到调用方服务再转发出去。
 */
@FeignClient(
        name = "file-service",
        contextId = "file-service-client",
        url = "${file.client.base-url:${FILE_SERVICE_URL:http://127.0.0.1:9011}}",
        configuration = FileFeignConfig.class)
public interface FileApi {

    /** 上传文件，返回元数据（base64 内联，小文件用；大文件走 uploadBinary） */
    @PostMapping("/internal/files/upload")
    R<FileMeta> upload(@RequestBody FileUploadRequest request);

    /**
     * 二进制流式上传（multipart/form-data），字节不经 base64 编码，避免大文件被
     * Jackson maxStringLength(20MB 字符) 拦截、以及 base64 带来的内存翻倍。大文件（如 APK）走此接口。
     * 由 Spring Cloud OpenFeign 的 SpringMultipartEncoder 编码；file-service 的 multipart 上限需 ≥ 业务文件大小。
     */
    @PostMapping(value = "/internal/files/upload-binary", consumes = "multipart/form-data")
    R<FileMeta> uploadBinary(
            @RequestPart("file") MultipartFile file,
            @RequestParam("bizType") String bizType,
            @RequestParam("visibility") String visibility,
            @RequestParam("originalName") String originalName,
            @RequestParam(value = "ownerType", required = false) String ownerType,
            @RequestParam(value = "ownerId", required = false) String ownerId,
            @RequestParam(value = "uploaderId", required = false) Long uploaderId);

    /** 按 ID 查询元数据，不存在返回 data=null */
    @GetMapping("/internal/files/{id}")
    R<FileMeta> meta(@PathVariable("id") String id);

    /** 批量按 ID 查询元数据 */
    @GetMapping("/internal/files/metas")
    R<List<FileMeta>> metas(@RequestParam("ids") String ids);

    /** 生成临时访问 URL（私有文件用于鉴权下载，公开文件用于签名直链） */
    @PostMapping("/internal/files/{id}/sign")
    R<SignUrlResult> sign(@PathVariable("id") String id, @RequestBody SignUrlRequest request);

    /** 读取文件内容（base64），仅供确实需要字节回传的服务端场景使用 */
    @GetMapping("/internal/files/{id}/content")
    R<String> content(@PathVariable("id") String id);

    /**
     * 按水印配置烧录后的文件内容（base64），供业务服务下载附件时使用。
     * 无水印配置或不适用时返回原文件字节。身份信息由调用方传入，file 服务不依赖登录态。
     */
    @PostMapping("/internal/files/watermarked-content")
    R<String> watermarkedContent(@RequestBody WatermarkContentRequest request);

    /** 软删除 */
    @DeleteMapping("/internal/files/{id}")
    R<Void> delete(@PathVariable("id") String id);

    /** 注册旧路径别名（存量迁移，幂等） */
    @PostMapping("/internal/files/alias/register")
    R<Void> registerAlias(@RequestBody FileAliasRequest request);
}
