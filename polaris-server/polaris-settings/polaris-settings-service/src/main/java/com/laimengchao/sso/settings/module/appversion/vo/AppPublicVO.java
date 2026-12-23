package com.laimengchao.sso.settings.module.appversion.vo;

import lombok.Data;

/** 公开只读版本信息：仅暴露版本号，不含签名下载链接、校验值与内部文件信息。 */
@Data
public class AppPublicVO {

    private String versionName;

    private Integer versionCode;
}
