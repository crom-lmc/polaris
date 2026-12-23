package com.laimengchao.sso.settings.module.appversion.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.settings.module.appversion.service.AppVersionService;
import com.laimengchao.sso.settings.module.appversion.vo.AppLatestVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppPublicVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppReleaseVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * App 开屏检测：只需登录态（scope token），不挂管理权限。
 * 未配置版本 / 版本一致一律放行，不让普通员工卡在开屏页。
 */
@RestController
@RequestMapping("/api/settings/app/version")
@RequiredArgsConstructor
public class AppVersionController {

    private final AppVersionService appVersionService;

    @GetMapping("/latest")
    public R<AppLatestVO> latest(@RequestParam(value = "current", required = false) String current) {
        return R.ok(appVersionService.latest(current));
    }

    /** 公开只读：推广页展示当前线上 App 版本，只返回版本名与版本码，不含签名下载链接。 */
    @GetMapping("/public")
    public R<AppPublicVO> publicVersion() {
        var current = appVersionService.current();
        var vo = new AppPublicVO();
        if (current != null) {
            vo.setVersionName(current.getVersionName());
            vo.setVersionCode(current.getVersionCode());
        }
        return R.ok(vo);
    }

    /** 「关于 - 版本说明」：读取后台已发布版本的更新说明，按发布时间倒叙。 */
    @GetMapping("/releases")
    public R<List<AppReleaseVO>> releases() {
        return R.ok(appVersionService.releases());
    }
}
