-- 308-settings-app-version.sql
-- App 版本更新与 APK 分发（单版本模型）：
--   settings 库保存「当前唯一版本」元数据（app_version 全表仅一条 deleted=0 记录）；
--   APK 字节交统一文件服务 polaris_file 存储（biz_type=app_apk，私有 + 短时效签名下载）。
-- 权限：菜单 settings:appversion:view + 管理按钮 settings:appversion:manage，
--   授予 SUPER_ADMIN / SETTINGS_ADMIN / SETTINGS_STAFF（开发、配置管理员与配置专员）。
-- App 的 /version/latest 只需登录态，不挂管理权限，普通员工也能检测更新。

-- 1. 版本表
CREATE TABLE IF NOT EXISTS settings.app_version (
  `id`           BIGINT       NOT NULL COMMENT '雪花ID',
  `active`       TINYINT      NOT NULL DEFAULT 0 COMMENT '是否当前生效：1=生效（全表仅一条），0=历史/已清空',
  `version_name` VARCHAR(32)  NOT NULL COMMENT '展示版本号，如 1.2.0',
  `version_code` INT          NOT NULL COMMENT '递增构建号',
  `change_log`   TEXT                  COMMENT '更新说明',
  `file_id`      VARCHAR(64)  NOT NULL COMMENT '文件服务 FileObject.id',
  `apk_name`     VARCHAR(255)          COMMENT '原始文件名',
  `apk_size`     BIGINT       NOT NULL DEFAULT 0 COMMENT '字节数',
  `sha256`       VARCHAR(64)           COMMENT '文件摘要，App 下载后校验',
  `uploader_id`  BIGINT                COMMENT '上传者 accountId',
  `created_at`   DATETIME              DEFAULT NULL,
  `updated_at`   DATETIME              DEFAULT NULL,
  `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_alive` (`deleted`),
  KEY `idx_active` (`active`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='App 发布历史（仅一条 active=1 生效版本）';

-- 2. 文件存储策略：APK 单文件 200MB、私有、强制私有，App 下载走签名 URL
CREATE TABLE IF NOT EXISTS polaris_file.file_storage_policy_bak_308 LIKE polaris_file.file_storage_policy;
INSERT IGNORE INTO polaris_file.file_storage_policy_bak_308
  SELECT * FROM polaris_file.file_storage_policy WHERE biz_type = 'app_apk';
INSERT IGNORE INTO polaris_file.file_storage_policy
  (`id`,`biz_type`,`biz_name`,`max_size_mb`,`allowed_ext`,`default_visibility`,`force_private`,`enabled`,`remark`,`created_at`)
SELECT 9200000000000000015, 'app_apk', 'App 安装包', 200, 'apk', 'PRIVATE', 1, 1,
       'App 版本更新 APK；私有存储，App 下载走短时效签名 URL，覆盖版本时清理旧文件', NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM polaris_file.file_storage_policy WHERE biz_type = 'app_apk');

-- 3. 权限树：菜单 + 管理按钮（固定 ID，避开已占用段；按 code 判重）
CREATE TABLE IF NOT EXISTS sso_ms.bak_308_sso_permission LIKE sso_ms.sso_permission;
INSERT IGNORE INTO sso_ms.bak_308_sso_permission
  SELECT * FROM sso_ms.sso_permission
  WHERE code IN ('settings:appversion:view', 'settings:appversion:manage');

INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612180000000001, 'settings:appversion:view', 'App 版本', 1, 0, 17,
       'App 版本更新与 APK 分发', NOW(), NOW(), 0, 'settings'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code = 'settings:appversion:view');

INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612180000000002, 'settings:appversion:manage', '发布 / 清空版本', 2, 202612180000000001, 0,
       '上传 APK 覆盖当前版本、清空版本', NOW(), NOW(), 0, 'settings'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code = 'settings:appversion:manage');

-- 4. 授权：开发相关角色（超管、配置管理员、配置专员）同时拿到菜单与按钮
INSERT IGNORE INTO sso_ms.sso_role_permission (`role_id`,`permission_id`)
SELECT r.`id`, p.`id`
FROM sso_ms.sso_role r
JOIN sso_ms.sso_permission p ON p.`deleted` = 0
  AND p.`code` IN ('settings:appversion:view', 'settings:appversion:manage')
WHERE r.`deleted` = 0
  AND r.`code` IN ('SUPER_ADMIN', 'SETTINGS_ADMIN', 'SETTINGS_STAFF');

-- 验证
SELECT id, version_name, version_code, file_id FROM settings.app_version;
SELECT id, biz_type, max_size_mb, allowed_ext FROM polaris_file.file_storage_policy WHERE biz_type = 'app_apk';
SELECT r.code, p.code AS permission_code
FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_role r ON r.id = rp.role_id
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id
WHERE p.code IN ('settings:appversion:view', 'settings:appversion:manage')
ORDER BY r.code, p.code;
