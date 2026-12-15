-- ============================================================
-- 292 审计事件增加客户端来源列 client_type（web/app）
-- 配套 App 基础设施阶段 A：网关从 JWT 的 ct 声明透传来源，
-- 审计落库后可在审计中心按 web/app 区分请求来源。
-- 幂等：列/索引存在则跳过；存量数据统一回填 web。
-- 目标库：audit_ms（audit_event 所在库），在 MySQL 容器执行。
-- ============================================================
SET NAMES utf8mb4;

-- 1) 增加列（MySQL 5.7 无 ADD COLUMN IF NOT EXISTS，用 information_schema 判定）
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'audit_event'
    AND COLUMN_NAME = 'client_type'
);
SET @sql_add = IF(@col_exists = 0,
  'ALTER TABLE `audit_event` ADD COLUMN `client_type` varchar(16) NOT NULL DEFAULT ''web'' COMMENT ''客户端来源：web/app（存量默认 web）'' AFTER `login_type`',
  'SELECT 1');
PREPARE stmt_add FROM @sql_add;
EXECUTE stmt_add;
DEALLOCATE PREPARE stmt_add;

-- 2) 存量数据回填 web（仅空值或非法值；旧数据没有该列时上一步已给默认值 web）
UPDATE `audit_event`
   SET `client_type` = 'web'
 WHERE `client_type` IS NULL OR `client_type` = '' OR `client_type` NOT IN ('web','app');

-- 3) 增加联合索引（按 app+类别+来源+时间 的组合筛选加速）
SET @idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'audit_event'
    AND INDEX_NAME = 'idx_app_category_client_time'
);
SET @sql_idx = IF(@idx_exists = 0,
  'ALTER TABLE `audit_event` ADD KEY `idx_app_category_client_time` (`app`,`event_category`,`client_type`,`created_at`)',
  'SELECT 1');
PREPARE stmt_idx FROM @sql_idx;
EXECUTE stmt_idx;
DEALLOCATE PREPARE stmt_idx;

-- 4) 核对
SELECT client_type, COUNT(*) AS cnt FROM `audit_event` GROUP BY client_type;
SHOW INDEX FROM `audit_event` WHERE Key_name = 'idx_app_category_client_time';
