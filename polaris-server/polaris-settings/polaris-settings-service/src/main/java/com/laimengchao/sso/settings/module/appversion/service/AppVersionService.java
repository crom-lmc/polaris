package com.laimengchao.sso.settings.module.appversion.service;

import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.settings.module.appversion.vo.AppLatestVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppReleaseVO;
import com.laimengchao.sso.settings.module.appversion.vo.AppVersionVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * App 版本管理：草稿 / 已上线 / 已下线三态 + 发布历史。
 * 上传只留草稿，不自动生效；上线时把原上线版本置为已下线，全表最多一条 ONLINE；
 * 开屏检测只认上线版本。
 */
public interface AppVersionService {

    /** 管理端查询当前上线版本，未配置返回 null。 */
    AppVersionVO current();

    /** 管理端查询发布历史（真分页，按上传时间倒序）。 */
    PageResult<AppVersionVO> page(long current, long size);

    /** App 开屏检测：服务端无上线版本或版本一致时 hasUpdate=false。 */
    AppLatestVO latest(String currentVersion);

    /** App「关于-版本说明」：已发布版本（ONLINE/OFFLINE）按发布时间倒叙，草稿不展示。 */
    List<AppReleaseVO> releases();

    /** 上传 APK 存为草稿（不自动上线、不影响当前上线版本），返回草稿信息。 */
    AppVersionVO upload(MultipartFile apk, String versionName, Integer versionCode, String changeLog);

    /** 上线指定版本：原上线版本转为已下线，目标版本置为已上线；重复上线幂等。 */
    AppVersionVO launch(String id);

    /** 下线当前上线版本（紧急回滚开关），未配置时不报错；APK 保留以便重新上线。 */
    void clear();
}
