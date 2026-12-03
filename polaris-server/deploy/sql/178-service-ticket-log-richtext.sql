-- 178 服务台处理记录支持富文本 HTML：svc_ticket_log.note varchar(500) -> TEXT。
-- 执行库：polaris_service。中文 SQL 请用 --default-character-set=utf8mb4。
-- 幂等：information_schema 判断列类型，重复执行不重复 ALTER；执行前备份日志表。

USE `polaris_service`;

CREATE TABLE IF NOT EXISTS `bak_178_svc_ticket_log` AS SELECT * FROM `svc_ticket_log`;

SET @sql = (SELECT IF(COUNT(*) = 0 OR MAX(DATA_TYPE) = 'text',
    'SELECT 1',
    'ALTER TABLE `svc_ticket_log` MODIFY COLUMN `note` TEXT NOT NULL COMMENT ''处理记录/流转说明，NOTE 为富文本 HTML''')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_service'
    AND TABLE_NAME = 'svc_ticket_log'
    AND COLUMN_NAME = 'note');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, COLUMN_TYPE
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'polaris_service'
  AND TABLE_NAME = 'svc_ticket_log'
  AND COLUMN_NAME = 'note';
