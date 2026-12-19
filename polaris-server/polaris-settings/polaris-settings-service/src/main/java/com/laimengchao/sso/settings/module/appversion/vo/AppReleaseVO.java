package com.laimengchao.sso.settings.module.appversion.vo;

import lombok.Data;

/**
 * App「关于 - 版本说明」展示用的发布记录（仅已发布版本，倒叙）。
 * 只暴露版本号、更新说明与发布时间，不含下载地址/上传者等后台字段。
 */
@Data
public class AppReleaseVO {

    private String versionName;

    private Integer versionCode;

    /** 后台上传版本时填写的更新说明 */
    private String changeLog;

    /** 发布时间，格式 yyyy-MM-dd HH:mm */
    private String publishedAt;
}
