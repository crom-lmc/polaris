package com.laimengchao.sso.settings.module.appversion.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.laimengchao.sso.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** App 发布历史：每次上传留一条记录，仅一条 active=1 为当前生效版本（开屏强制更新只认它）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("app_version")
public class AppVersion extends BaseEntity {

    /** 是否当前上线：1=上线（全表仅一条），0=草稿或已下线；与 status 同步维护 */
    private Integer active;

    /** 发布状态：DRAFT=草稿 / ONLINE=已上线 / OFFLINE=已下线（全表最多一条 ONLINE） */
    private String status;

    /** 展示版本号，如 1.2.0 */
    private String versionName;

    /** 递增构建号 */
    private Integer versionCode;

    /** 更新说明 */
    private String changeLog;

    /** 统一文件服务的文件 ID */
    private String fileId;

    /** 原始文件名 */
    private String apkName;

    /** 字节数 */
    private Long apkSize;

    /** 文件摘要 */
    private String sha256;

    /** 上传者 accountId */
    private Long uploaderId;
}
