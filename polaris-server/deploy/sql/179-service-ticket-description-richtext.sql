-- 179 服务台工单问题描述支持富文本 HTML：svc_ticket.description varchar(2000) -> TEXT。
-- 执行库：polaris_service。中文 SQL 请用 --default-character-set=utf8mb4。
-- 幂等：information_schema 判断列类型，重复执行不重复 ALTER；执行前备份描述列。

USE `polaris_service`;

CREATE TABLE IF NOT EXISTS `bak_179_svc_ticket_description` AS
  SELECT `id`, `description` FROM `svc_ticket`;

SET @sql = (SELECT IF(COUNT(*) = 0 OR MAX(DATA_TYPE) = 'text',
    'SELECT 1',
    'ALTER TABLE `svc_ticket` MODIFY COLUMN `description` TEXT NOT NULL COMMENT ''问题描述（富文本 HTML）''')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_service'
    AND TABLE_NAME = 'svc_ticket'
    AND COLUMN_NAME = 'description');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, COLUMN_TYPE
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'polaris_service'
  AND TABLE_NAME = 'svc_ticket'
  AND COLUMN_NAME = 'description';
