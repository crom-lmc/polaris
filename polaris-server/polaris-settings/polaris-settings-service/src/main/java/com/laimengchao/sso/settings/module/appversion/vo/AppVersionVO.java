package com.laimengchao.sso.settings.module.appversion.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/** 管理端展示的当前版本信息；无版本时后端返回 data=null。 */
@Data
public class AppVersionVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /** 是否当前上线：1=上线（开屏强制更新指向它），0=草稿/已下线 */
    private Integer active;

    /** 发布状态：DRAFT=草稿 / ONLINE=已上线 / OFFLINE=已下线 */
    private String status;

    private String versionName;

    private Integer versionCode;

    private String changeLog;

    private String apkName;

    private Long apkSize;

    private String sha256;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long uploaderId;

    private String uploaderName;

    /** 现签的下载地址（15 分钟），仅供后台核验，不落库 */
    private String downloadUrl;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
