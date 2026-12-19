-- 311-app-version-status-launch.sql
-- App 版本管理升级：草稿 / 已上线 / 已下线三态 + 手动上线。
-- 308/309 的 active=1 表示生效、active=0 表示历史；本脚本加 status 列并回填：
--   active=1 -> ONLINE（当前上线，全表最多一条），active=0 -> OFFLINE（历史归档）。
-- 上传新 APK 只落 DRAFT，不自动上线；上线按钮 settings:appversion:launch 单独授权。
-- 幂等：列/索引/权限按 information_schema 与 code 判重；执行前备份权限表。

-- 0. 备份权限树
CREATE TABLE IF NOT EXISTS sso_ms.bak_311_sso_permission LIKE sso_ms.sso_permission;
INSERT IGNORE INTO sso_ms.bak_311_sso_permission
  SELECT * FROM sso_ms.sso_permission
  WHERE code IN ('settings:appversion:launch', 'settings:appversion:manage');

-- 1. app_version 加 status 列
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'settings' AND TABLE_NAME = 'app_version' AND COLUMN_NAME = 'status'
);
SET @sql_add = IF(@col_exists = 0,
  'ALTER TABLE settings.app_version ADD COLUMN `status` VARCHAR(16) NOT NULL DEFAULT ''DRAFT'' COMMENT ''发布状态：DRAFT=草稿/ONLINE=已上线/OFFLINE=已下线'' AFTER `active`',
  'SELECT 1');
PREPARE stmt_add FROM @sql_add;
EXECUTE stmt_add;
DEALLOCATE PREPARE stmt_add;

-- 2. 回填存量：原 active=1 -> ONLINE，active=0 -> OFFLINE（本脚本前不存在草稿）
UPDATE settings.app_version
SET status = IF(active = 1, 'ONLINE', 'OFFLINE')
WHERE status = 'DRAFT' OR status = '';

-- 3. 加索引（判重后 ADD）
SET @idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'settings' AND TABLE_NAME = 'app_version' AND INDEX_NAME = 'idx_status'
);
SET @sql_idx = IF(@idx_exists = 0,
  'ALTER TABLE settings.app_version ADD KEY `idx_status` (`status`,`deleted`)',
  'SELECT 1');
PREPARE stmt_idx FROM @sql_idx;
EXECUTE stmt_idx;
DEALLOCATE PREPARE stmt_idx;

-- 4. 权限树：上线按钮挂「App 版本」菜单下（按 code 判重，固定 ID 避开占用段）
INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612180000000003, 'settings:appversion:launch', '上线版本', 2, 202612180000000001, 1,
       '将草稿/已下线版本上线，原上线版本自动转为已下线', NOW(), NOW(), 0, 'settings'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code = 'settings:appversion:launch');

-- 5. 授权：开发相关角色（超管、配置管理员、配置专员）拿到上线按钮
INSERT IGNORE INTO sso_ms.sso_role_permission (`role_id`,`permission_id`)
SELECT r.`id`, p.`id`
FROM sso_ms.sso_role r
JOIN sso_ms.sso_permission p ON p.`deleted` = 0 AND p.`code` = 'settings:appversion:launch'
WHERE r.`deleted` = 0
  AND r.`code` IN ('SUPER_ADMIN', 'SETTINGS_ADMIN', 'SETTINGS_STAFF');

-- 6. 清空/下线按钮已移除：manage 权限节点由「发布 / 清空版本」更名为「上传新版本」，只保留上传语义
UPDATE sso_ms.sso_permission
SET `name` = '上传新版本',
    `remark` = '上传新 APK 为草稿',
    `updated_at` = NOW()
WHERE `code` = 'settings:appversion:manage';

-- 验证
SELECT id, active, status, version_name, version_code FROM settings.app_version ORDER BY created_at DESC;
SELECT r.code AS role_code, p.code AS permission_code
FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_role r ON r.id = rp.role_id
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id
WHERE p.code IN ('settings:appversion:view', 'settings:appversion:manage', 'settings:appversion:launch')
ORDER BY r.code, p.code;
