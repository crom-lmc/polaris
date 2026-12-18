package com.laimengchao.sso.settings.module.appversion.vo;

import lombok.Data;

/** 开屏检测响应：服务端无版本或已是最新版时 hasUpdate=false，其余字段可空。 */
@Data
public class AppLatestVO {

    private boolean hasUpdate;

    /** 有更新时恒为 true：服务端只有一个版本且开屏强制更新 */
    private boolean force;

    private String versionName;

    private Integer versionCode;

    private String changeLog;

    private Long apkSize;

    private String sha256;

    /** 每次请求现签的 APK 下载地址（15 分钟） */
    private String downloadUrl;
}
