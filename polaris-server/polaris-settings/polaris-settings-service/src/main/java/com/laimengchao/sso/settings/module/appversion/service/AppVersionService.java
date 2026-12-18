package com.laimengchao.sso.settings.module.appversion.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.module.appversion.vo.AppLatestVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppVersionVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * App 版本管理：单一生效版本 + 发布历史。
 * 每次上传留一条记录并置为生效，旧版本归档为历史；开屏检测只认生效版本。
 */
public interface AppVersionService {

    /** 管理端查询当前生效版本，未配置返回 null。 */
    AppVersionVO current();

    /** 管理端查询发布历史（真分页，按上传时间倒序）。 */
    PageResult<AppVersionVO> page(long current, long size);

    /** App 开屏检测：服务端无生效版本或版本一致时 hasUpdate=false。 */
    AppLatestVO latest(String currentVersion);

    /** 上传 APK 发布新版本（新增记录并置为生效，旧版本归档），返回新版本信息。 */
    AppVersionVO upload(MultipartFile apk, String versionName, Integer versionCode, String changeLog);

    /** 清空当前生效版本（紧急回滚开关），归档为历史，未配置时不报错。 */
    void clear();
}
