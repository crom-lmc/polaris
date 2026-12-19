package com.laimengchao.sso.settings.module.appversion.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.file.client.dto.FileMeta;
import com.laimengchao.sso.file.client.dto.SignUrlRequest;
import com.laimengchao.sso.settings.common.SettingsErrorCode;
import com.laimengchao.sso.settings.module.appversion.entity.AppVersion;
import com.laimengchao.sso.settings.module.appversion.mapper.AppVersionMapper;
import com.laimengchao.sso.settings.module.appversion.service.AppVersionService;
import com.laimengchao.sso.settings.module.appversion.vo.AppLatestVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppReleaseVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppVersionVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * App 版本管理：草稿 / 已上线 / 已下线三态 + 发布历史。
 * 上传只留草稿并存入 APK，不自动生效；上线把原上线版本置为已下线，全表最多一条 ONLINE；
 * 开屏检测只认上线版本。下线版本保留 APK，可再次上线，故不清理文件。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppVersionServiceImpl implements AppVersionService {

    private static final String APK_BIZ_TYPE = "app_apk";
    private static final String APK_OWNER_TYPE = "APP_VERSION";
    private static final long MAX_APK_BYTES = 200L * 1024 * 1024;
    private static final long SIGN_EXPIRE_SECONDS = 900L;

    /** 发布状态：草稿 / 已上线 / 已下线 */
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_ONLINE = "ONLINE";
    public static final String STATUS_OFFLINE = "OFFLINE";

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
        // 仅当线上版本高于当前版本才提示更新：版本相等或线上更低（如测试后回退基线）都不提示，避免降级误弹。
        if (entity == null || compareVersion(entity.getVersionName(), currentVersion) <= 0) {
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
    public List<AppReleaseVO> releases() {
        List<AppVersion> rows = appVersionMapper.selectList(Wrappers.<AppVersion>lambdaQuery()
                .in(AppVersion::getStatus, STATUS_ONLINE, STATUS_OFFLINE)
                .eq(AppVersion::getDeleted, 0)
                .orderByDesc(AppVersion::getCreatedAt));
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        return rows.stream().map(row -> {
            AppReleaseVO vo = new AppReleaseVO();
            vo.setVersionName(row.getVersionName());
            vo.setVersionCode(row.getVersionCode());
            vo.setChangeLog(row.getChangeLog());
            vo.setPublishedAt(row.getCreatedAt() == null ? "" : row.getCreatedAt().format(fmt));
            return vo;
        }).collect(java.util.stream.Collectors.toList());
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

        // 上传时以「当前上线版本」为基线校验，草稿之间可重复上传但不得低于已上线版本
        AppVersion online = currentEntity();
        if (online != null && isLower(versionName, versionCode, online)) {
            throw new BizException(SettingsErrorCode.APP_VERSION_DOWNGRADE);
        }

        var user = SecurityUtils.currentUser()
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED));
        // 二进制流式转发：APK 字节经 multipart 直传 file 服务，不走 base64，
        // 避免 Jackson 字符串上限(20MB 字符)与 base64 内存翻倍，正式包(17MB+)才能上传成功。
        var uploadResp = fileApi.uploadBinary(apk, APK_BIZ_TYPE, "PRIVATE", apkName,
                APK_OWNER_TYPE, versionName, user.getAccountId());
        if (uploadResp == null || !uploadResp.ok() || uploadResp.getData() == null
                || !StringUtils.hasText(uploadResp.getData().getId())) {
            String msg = uploadResp == null ? "文件服务无响应" : uploadResp.getMessage();
            throw new BizException(SettingsErrorCode.APP_VERSION_FILE_FAILED, msg);
        }
        FileMeta meta = uploadResp.getData();
        String sha256 = meta.getSha256();

        // 上传仅落草稿：当前上线版本不受影响，APK 保留等待上线动作
        AppVersion entity = new AppVersion();
        entity.setActive(0);
        entity.setStatus(STATUS_DRAFT);
        entity.setVersionName(versionName);
        entity.setVersionCode(versionCode);
        entity.setChangeLog(changeLog == null ? "" : changeLog.trim());
        entity.setFileId(meta.getId());
        entity.setApkName(apkName);
        entity.setApkSize(meta.getSize() != null ? meta.getSize() : apk.getSize());
        entity.setSha256(sha256);
        entity.setUploaderId(user.getAccountId());
        appVersionMapper.insert(entity);
        return toVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppVersionVO launch(String id) {
        if (!StringUtils.hasText(id)) {
            throw new BizException(SettingsErrorCode.APP_VERSION_INVALID, "请选择要上线的版本");
        }
        AppVersion target = appVersionMapper.selectById(id);
        if (target == null) {
            throw new BizException(SettingsErrorCode.APP_VERSION_INVALID, "版本不存在或已被删除");
        }
        if (STATUS_ONLINE.equals(target.getStatus())) {
            // 重复上线幂等：已是上线版本直接返回，不改状态
            return toVO(target);
        }

        AppVersion online = currentEntity();
        if (online != null && !online.getId().equals(target.getId()) && isLower(target.getVersionName(), target.getVersionCode(), online)) {
            throw new BizException(SettingsErrorCode.APP_VERSION_DOWNGRADE);
        }

        // 先把原上线版本置为已下线（保留 APK，可回滚重新上线），只更新状态列
        if (online != null && !online.getId().equals(target.getId())) {
            AppVersion offline = new AppVersion();
            offline.setId(online.getId());
            offline.setActive(0);
            offline.setStatus(STATUS_OFFLINE);
            appVersionMapper.updateById(offline);
        }

        AppVersion launched = new AppVersion();
        launched.setId(target.getId());
        launched.setActive(1);
        launched.setStatus(STATUS_ONLINE);
        appVersionMapper.updateById(launched);
        target.setActive(1);
        target.setStatus(STATUS_ONLINE);
        return toVO(target);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clear() {
        AppVersion entity = currentEntity();
        if (entity == null) {
            return;
        }
        // 下线当前版本：开屏不再提示更新；APK 保留，可在列表重新上线
        AppVersion offline = new AppVersion();
        offline.setId(entity.getId());
        offline.setActive(0);
        offline.setStatus(STATUS_OFFLINE);
        appVersionMapper.updateById(offline);
    }

    /** 当前上线版本：status=ONLINE 且未逻辑删除；历史脏数据（多条 active=1）取最近一条。 */
    private AppVersion currentEntity() {
        List<AppVersion> rows = appVersionMapper.selectList(Wrappers.<AppVersion>lambdaQuery()
                .eq(AppVersion::getStatus, STATUS_ONLINE)
                .orderByDesc(AppVersion::getUpdatedAt));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private AppVersionVO toVO(AppVersion entity) {
        AppVersionVO vo = new AppVersionVO();
        vo.setId(entity.getId());
        vo.setActive(entity.getActive());
        vo.setStatus(entity.getStatus());
        vo.setVersionName(entity.getVersionName());
        vo.setVersionCode(entity.getVersionCode());
        vo.setChangeLog(entity.getChangeLog());
        vo.setApkName(entity.getApkName());
        vo.setApkSize(entity.getApkSize());
        vo.setSha256(entity.getSha256());
        vo.setUploaderId(entity.getUploaderId());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        // 仅上线版本签下载地址：草稿/已下线版本的签名没有使用方，避免无谓调用 file 服务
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

    /** 候选版本是否低于基线：构建号或展示版本号任一更低即视为降级。 */
    private static boolean isLower(String versionName, Integer versionCode, AppVersion baseline) {
        return versionCode < baseline.getVersionCode()
                || compareVersion(versionName, baseline.getVersionName()) < 0;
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

}
