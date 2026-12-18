-- 309-app-version-history.sql
-- App 版本管理升级：单一生效版本 + 发布历史。
-- 308 已建 app_version 表（单版本模型），本脚本加 active 列与索引：
--   active=1 为当前生效版本（开屏强制更新只认它，全表仅一条）；
--   active=0 为被覆盖的历史版本或已清空的旧版本，列表可分页追溯。
-- 幂等：列/索引存在则跳过。生产当前 app_version 无数据，现有记录补 active=0 兜底。

-- 1. 加 active 列（MySQL 5.7 用 information_schema 判重，避免重复 ADD 报错）
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'settings' AND TABLE_NAME = 'app_version' AND COLUMN_NAME = 'active'
);
SET @sql_add = IF(@col_exists = 0,
  'ALTER TABLE settings.app_version ADD COLUMN `active` TINYINT NOT NULL DEFAULT 0 COMMENT ''是否当前生效：1=生效，0=历史/已清空'' AFTER `id`',
  'SELECT 1');
PREPARE stmt_add FROM @sql_add;
EXECUTE stmt_add;
DEALLOCATE PREPARE stmt_add;

-- 2. 存量数据兜底：升级前若有记录，第一条（最新）置为生效，其余归档
UPDATE settings.app_version a
JOIN (
  SELECT id FROM (
    SELECT id, @rn := @rn + 1 AS rn
    FROM settings.app_version, (SELECT @rn := 0) t
    WHERE deleted = 0
    ORDER BY updated_at DESC, id DESC
  ) x WHERE rn = 1
) latest ON latest.id = a.id
SET a.active = 1
WHERE a.active = 0;

-- 3. 加索引（判重后 ADD）
SET @idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'settings' AND TABLE_NAME = 'app_version' AND INDEX_NAME = 'idx_active'
);
SET @sql_idx = IF(@idx_exists = 0,
  'ALTER TABLE settings.app_version ADD KEY `idx_active` (`active`,`deleted`)',
  'SELECT 1');
PREPARE stmt_idx FROM @sql_idx;
EXECUTE stmt_idx;
DEALLOCATE PREPARE stmt_idx;

-- 验证
SELECT id, active, version_name, version_code FROM settings.app_version ORDER BY created_at DESC;
