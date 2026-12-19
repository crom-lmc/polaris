package com.laimengchao.sso.settings.module.appversion.controller;

import com.laimengchao.sso.audit.client.annotation.AuditLog;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.settings.module.appversion.service.AppVersionService;
import com.laimengchao.sso.settings.module.appversion.vo.AppVersionVO;
import com.laimengchao.sso.settings.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** App 版本管理（settings-web）：单一生效版本 + 发布历史列表；上传发布新版本，清空停止提示。 */
@RestController
@RequestMapping("/api/settings/app/version")
@RequiredArgsConstructor
public class AdminAppVersionController {

    private final AppVersionService appVersionService;

    @GetMapping
    @Permit(PermissionCodes.APP_VERSION_MANAGE)
    public R<AppVersionVO> current() {
        return R.ok(appVersionService.current());
    }

    /** 发布历史真分页：page/size 下推后端，分页条固定右下角由前端渲染。 */
    @GetMapping("/list")
    @Permit(PermissionCodes.APP_VERSION_MANAGE)
    public R<PageResult<AppVersionVO>> list(@RequestParam(defaultValue = "1") long current,
                                            @RequestParam(defaultValue = "20") long size) {
        return R.ok(appVersionService.page(current, size));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Permit(PermissionCodes.APP_VERSION_MANAGE)
    @AuditLog(action = "APP_VERSION_UPLOAD", targetType = "APP_VERSION")
    public R<AppVersionVO> upload(
            @RequestPart("apk") MultipartFile apk,
            @RequestParam("versionName") String versionName,
            @RequestParam("versionCode") Integer versionCode,
            @RequestParam(value = "changeLog", required = false) String changeLog) {
        return R.ok(appVersionService.upload(apk, versionName, versionCode, changeLog));
    }

    /** 上线指定版本：原上线版本自动转为已下线，全表始终最多一条生效版本。 */
    @PostMapping("/{id}/launch")
    @Permit(PermissionCodes.APP_VERSION_LAUNCH)
    @AuditLog(action = "APP_VERSION_LAUNCH", targetType = "APP_VERSION")
    public R<AppVersionVO> launch(@PathVariable("id") String id) {
        return R.ok(appVersionService.launch(id));
    }

    /** 紧急回滚：下线当前版本后所有 App 开屏直接放行。 */
    @DeleteMapping
    @Permit(PermissionCodes.APP_VERSION_MANAGE)
    @AuditLog(action = "APP_VERSION_DELETE", targetType = "APP_VERSION")
    public R<Void> clear() {
        appVersionService.clear();
        return R.ok();
    }
}
