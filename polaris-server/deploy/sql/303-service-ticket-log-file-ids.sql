-- 303 服务台处理记录支持附件：svc_ticket_log 增加 file_ids（逗号分隔，附件本体由文件服务托管）。
-- 执行库：polaris_service。中文 SQL 请用 --default-character-set=utf8mb4。
-- 幂等：information_schema 判断列是否存在，重复执行不重复 ALTER；执行前备份日志表。

USE `polaris_service`;

CREATE TABLE IF NOT EXISTS `bak_303_svc_ticket_log` AS SELECT * FROM `svc_ticket_log`;

SET @sql = (SELECT IF(COUNT(*) > 0, 'SELECT 1',
    'ALTER TABLE `svc_ticket_log` ADD COLUMN `file_ids` VARCHAR(1000) NULL DEFAULT NULL COMMENT ''处理记录附件 file_id，逗号分隔'' AFTER `note`')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_service'
    AND TABLE_NAME = 'svc_ticket_log'
    AND COLUMN_NAME = 'file_ids');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'polaris_service'
  AND TABLE_NAME = 'svc_ticket_log'
  AND COLUMN_NAME = 'file_ids';
