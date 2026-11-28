-- 62: 应收应付单附件（前端上传后业务表只存 file_id 列表）
-- 幂等：重复执行不报错
SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_ar_ap' AND COLUMN_NAME = 'file_ids'
);
SET @sql := IF(@col > 0,
  'SELECT 1',
  'ALTER TABLE `polaris_finance`.`fin_ar_ap` ADD COLUMN `file_ids` VARCHAR(1000) NULL DEFAULT NULL COMMENT ''附件 file_id 列表（逗号分隔）'' AFTER `summary`'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
