package com.laimengchao.sso.settings.module.appversion.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.file.client.dto.FileMeta;
import com.laimengchao.sso.file.client.dto.FileUploadRequest;
import com.laimengchao.sso.file.client.dto.SignUrlRequest;
import com.laimengchao.sso.settings.common.SettingsErrorCode;
import com.laimengchao.sso.settings.module.appversion.entity.AppVersion;
import com.laimengchao.sso.settings.module.appversion.mapper.AppVersionMapper;
import com.laimengchao.sso.settings.module.appversion.service.AppVersionService;
import com.laimengchao.sso.settings.module.appversion.vo.AppLatestVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppVersionVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * App 版本管理：单一生效版本 + 发布历史。每次上传新增一条并置 active=1，旧版本归档 active=0；
 * 开屏检测只认生效版本，旧 APK 在新版本提交后清理。APK 字节统一走 file 服务，settings 只存 file_id 与摘要。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppVersionServiceImpl implements AppVersionService {

    private static final String APK_BIZ_TYPE = "app_apk";
    private static final String APK_OWNER_TYPE = "APP_VERSION";
    private static final long MAX_APK_BYTES = 200L * 1024 * 1024;
    private static final long SIGN_EXPIRE_SECONDS = 900L;

    private final AppVersionMapper appVersionMapper;
    private final FileApi fileApi;

    @Override
    public AppVersionVO current() {
        AppVersion entity = currentEntity();
        return entity == null ? null : toVO(entity);
    }

    @Override
    public PageResult<AppVersionVO> page(long current, long size) {
        long pageNo = current <= 0 ? 1 : current;
        long pageSize = size <= 0 ? 20 : Math.min(size, 200);
        Page<AppVersion> ip = appVersionMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<AppVersion>lambdaQuery().orderByDesc(AppVersion::getCreatedAt));
        List<AppVersionVO> rows = ip.getRecords().stream().map(this::toVO).collect(java.util.stream.Collectors.toList());
        return PageResult.of(rows, ip.getTotal(), pageNo, pageSize);
    }

    @Override
    public AppLatestVO latest(String currentVersion) {
        AppLatestVO vo = new AppLatestVO();
        AppVersion entity = currentEntity();
        if (entity == null || sameVersion(currentVersion, entity.getVersionName())) {
            vo.setHasUpdate(false);
            vo.setForce(false);
            return vo;
        }
        vo.setHasUpdate(true);
        vo.setForce(true);
        vo.setVersionName(entity.getVersionName());
        vo.setVersionCode(entity.getVersionCode());
        vo.setChangeLog(entity.getChangeLog());
        vo.setApkSize(entity.getApkSize());
        vo.setSha256(entity.getSha256());
        // 点「立即更新」前 App 会重新调本接口取链接，避免签名过期
        String url = signedUrl(entity.getFileId(), "DOWNLOAD");
        if (url == null) {
            log.warn("App 版本签名失败：fileId={}", entity.getFileId());
        }
        vo.setDownloadUrl(url);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppVersionVO upload(MultipartFile apk, String versionName, Integer versionCode, String changeLog) {
        if (apk == null || apk.isEmpty()) {
            throw new BizException(SettingsErrorCode.APP_VERSION_INVALID, "请选择 APK 文件");
        }
        String apkName = apk.getOriginalFilename();
        if (!StringUtils.hasText(apkName) || !apkName.toLowerCase().endsWith(".apk")) {
            throw new BizException(SettingsErrorCode.APP_VERSION_INVALID, "仅支持 .apk 文件");
        }
        if (apk.getSize() > MAX_APK_BYTES) {
            throw new BizException(SettingsErrorCode.APP_VERSION_TOO_LARGE);
        }
        if (!StringUtils.hasText(versionName) || versionCode == null || versionCode <= 0) {
            throw new BizException(SettingsErrorCode.APP_VERSION_INVALID, "版本号与构建号必填");
        }
        versionName = versionName.trim();
        if (changeLog != null && changeLog.length() > 2000) {
            throw new BizException(SettingsErrorCode.APP_VERSION_INVALID, "更新说明最多 2000 字");
        }

        AppVersion previous = currentEntity();
        if (previous != null) {
            if (versionCode < previous.getVersionCode()
                    || compareVersion(versionName, previous.getVersionName()) < 0) {
                throw new BizException(SettingsErrorCode.APP_VERSION_DOWNGRADE);
            }
        }

        var user = SecurityUtils.currentUser()
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED));
        String content;
        try {
            content = Base64.getEncoder().encodeToString(apk.getBytes());
        } catch (Exception ex) {
            throw new BizException(SettingsErrorCode.APP_VERSION_INVALID, "读取 APK 失败：" + ex.getMessage());
        }
        FileUploadRequest request = new FileUploadRequest();
        request.setBizType(APK_BIZ_TYPE);
        request.setVisibility("PRIVATE");
        request.setOriginalName(apkName);
        request.setContentType("application/vnd.android.package-archive");
        request.setContent(content);
        request.setOwnerType(APK_OWNER_TYPE);
        request.setOwnerId(versionName);
        request.setUploaderId(user.getAccountId());

        var uploadResp = fileApi.upload(request);
        if (uploadResp == null || !uploadResp.ok() || uploadResp.getData() == null
                || !StringUtils.hasText(uploadResp.getData().getId())) {
            String msg = uploadResp == null ? "文件服务无响应" : uploadResp.getMessage();
            throw new BizException(SettingsErrorCode.APP_VERSION_FILE_FAILED, msg);
        }
        FileMeta meta = uploadResp.getData();
        String sha256 = StringUtils.hasText(meta.getSha256()) ? meta.getSha256() : localSha256(content);

        // 旧生效版本归档为历史（保留记录供列表追溯），新版本另起一条并置为生效
        if (previous != null) {
            previous.setActive(0);
            appVersionMapper.updateById(previous);
        }
        AppVersion entity = new AppVersion();
        entity.setActive(1);
        entity.setVersionName(versionName);
        entity.setVersionCode(versionCode);
        entity.setChangeLog(changeLog == null ? "" : changeLog.trim());
        entity.setFileId(meta.getId());
        entity.setApkName(apkName);
        entity.setApkSize(meta.getSize() != null ? meta.getSize() : apk.getSize());
        entity.setSha256(sha256);
        entity.setUploaderId(user.getAccountId());
        appVersionMapper.insert(entity);

        // 新版本提交成功后才删旧文件：归档记录只留元数据，APK 字节不再保留
        if (previous != null && StringUtils.hasText(previous.getFileId())
                && !previous.getFileId().equals(meta.getId())) {
            String oldFileId = previous.getFileId();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        deleteFileQuietly(oldFileId);
                    }
                });
            } else {
                deleteFileQuietly(oldFileId);
            }
        }
        return toVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clear() {
        AppVersion entity = currentEntity();
        if (entity == null) {
            return;
        }
        // 归档为历史（保留发布记录），开屏不再有生效版本即放行；APK 字节清理
        entity.setActive(0);
        appVersionMapper.updateById(entity);
        if (StringUtils.hasText(entity.getFileId())) {
            deleteFileQuietly(entity.getFileId());
        }
    }

    /** 当前生效版本：active=1 且未逻辑删除；历史脏数据（多条 active=1）取最近一条，不报 TooManyResults。 */
    private AppVersion currentEntity() {
        List<AppVersion> rows = appVersionMapper.selectList(Wrappers.<AppVersion>lambdaQuery()
                .eq(AppVersion::getActive, 1)
                .orderByDesc(AppVersion::getUpdatedAt));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private AppVersionVO toVO(AppVersion entity) {
        AppVersionVO vo = new AppVersionVO();
        vo.setId(entity.getId());
        vo.setActive(entity.getActive());
        vo.setVersionName(entity.getVersionName());
        vo.setVersionCode(entity.getVersionCode());
        vo.setChangeLog(entity.getChangeLog());
        vo.setApkName(entity.getApkName());
        vo.setApkSize(entity.getApkSize());
        vo.setSha256(entity.getSha256());
        vo.setUploaderId(entity.getUploaderId());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        // 历史版本 APK 已清理，签名只会得到死链，仅对生效版本签下载地址
        if (Integer.valueOf(1).equals(entity.getActive())) {
            vo.setDownloadUrl(signedUrl(entity.getFileId(), "VIEW"));
        }
        return vo;
    }

    private String signedUrl(String fileId, String purpose) {
        if (!StringUtils.hasText(fileId)) {
            return null;
        }
        try {
            SignUrlRequest req = new SignUrlRequest();
            req.setPurpose(purpose);
            req.setExpiresSeconds(SIGN_EXPIRE_SECONDS);
            var resp = fileApi.sign(fileId, req);
            return resp != null && resp.ok() && resp.getData() != null ? resp.getData().getUrl() : null;
        } catch (Exception ex) {
            log.warn("App 版本文件签名失败：fileId={} {}", fileId, ex.getMessage());
            return null;
        }
    }

    private void deleteFileQuietly(String fileId) {
        try {
            var resp = fileApi.delete(fileId);
            if (resp == null || !resp.ok()) {
                log.warn("旧 APK 清理失败：fileId={} {}", fileId, resp == null ? "无响应" : resp.getMessage());
            }
        } catch (Exception ex) {
            log.warn("旧 APK 清理失败：fileId={} {}", fileId, ex.getMessage());
        }
    }

    private static String localSha256(String base64) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            log.warn("本地计算 APK 摘要失败：{}", ex.getMessage());
            return null;
        }
    }

    /** 版本号按点分数字逐段比较；非数字兜底字符串比较。 */
    private static int compareVersion(String left, String right) {
        if (!StringUtils.hasText(left) || !StringUtils.hasText(right)) {
            return 0;
        }
        String[] a = left.trim().split("\\.");
        String[] b = right.trim().split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            String av = i < a.length ? a[i] : "0";
            String bv = i < b.length ? b[i] : "0";
            try {
                int cmp = Integer.compare(Integer.parseInt(av), Integer.parseInt(bv));
                if (cmp != 0) return cmp;
            } catch (NumberFormatException ex) {
                int cmp = av.compareToIgnoreCase(bv);
                if (cmp != 0) return cmp;
            }
        }
        return 0;
    }

    private static boolean sameVersion(String current, String server) {
        return !StringUtils.hasText(current) || compareVersion(current, server) == 0;
    }
}
