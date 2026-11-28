-- 63: 应付单按单笔付款申请建单，记录来源 FK 单号并防重复建单
-- 幂等：重复执行不报错
SET @col := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_ar_ap' AND COLUMN_NAME = 'payment_plan_no'
);
SET @sql := IF(@col > 0,
  'SELECT 1',
  'ALTER TABLE `polaris_finance`.`fin_ar_ap` ADD COLUMN `payment_plan_no` VARCHAR(40) NULL DEFAULT NULL COMMENT ''来源付款申请单号 FK-yyyy-XXXXXX'' AFTER `contract_no`'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
