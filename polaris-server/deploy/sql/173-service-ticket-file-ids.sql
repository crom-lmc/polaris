-- 服务台工单附件：业务表只存逗号分隔 file_id，文件本体由统一文件服务托管。
-- 幂等：MySQL 5.7 用 information_schema + PREPARE 条件加列，重复执行不报错。
-- 只改 polaris_service.svc_ticket，不动通用文件表与其它业务表。
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_service' AND TABLE_NAME = 'svc_ticket' AND COLUMN_NAME = 'file_ids'
);
SET @ddl = IF(@col_exists = 0,
  'ALTER TABLE `polaris_service`.`svc_ticket` ADD COLUMN `file_ids` varchar(1000) NOT NULL DEFAULT '''' COMMENT ''附件 file_id（逗号分隔），统一文件服务托管'' AFTER `description`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
