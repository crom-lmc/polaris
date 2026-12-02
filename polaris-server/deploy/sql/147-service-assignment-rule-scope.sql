-- 服务台分派规则简化：指定某个人负责哪些事项类型、哪些部门的工单。
-- 执行库：polaris_service（209 服务台服务连 106 MySQL 10.2.0.7）。
-- 幂等：information_schema 判断后 ALTER + 存量 item_code 回填 item_codes，重复执行不覆盖人工修改。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

USE `polaris_service`;

CREATE TABLE IF NOT EXISTS `bak_147_svc_assignment_rule` AS SELECT * FROM `svc_assignment_rule`;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `svc_assignment_rule` ADD COLUMN `item_codes` varchar(500) NOT NULL DEFAULT '''' COMMENT ''负责事项编码，逗号分隔；空表示全部事项'' AFTER `item_code`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_service' AND TABLE_NAME = 'svc_assignment_rule' AND COLUMN_NAME = 'item_codes');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE `svc_assignment_rule` ADD COLUMN `dept_names` varchar(1000) NOT NULL DEFAULT '''' COMMENT ''负责部门名称，逗号分隔；空表示全部部门'' AFTER `item_codes`',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_service' AND TABLE_NAME = 'svc_assignment_rule' AND COLUMN_NAME = 'dept_names');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE `svc_assignment_rule`
SET `item_codes` = `item_code`
WHERE (`item_codes` IS NULL OR `item_codes` = '')
  AND `item_code` IS NOT NULL AND `item_code` <> ''
  AND `deleted` = 0;

SELECT `id`, `name`, `item_code`, `item_codes`, `dept_names`, `handler_name`, `priority`, `enabled`
FROM `svc_assignment_rule`
WHERE `deleted` = 0
ORDER BY `priority` DESC, `created_at` DESC;
