-- 192 资产领用单字段补齐（2026-12-05）
-- 列表已有「预计归还」「用途」两列，但 ast_use 表与新建表单从未落库，导致永远为空。
-- 补齐：领用类型（领用/借用）、预计归还日期、用途、备注；同步字典值域与审批 form/field schema。
-- 全部语句幂等，可重复执行；执行前请备份 polaris_asset.ast_use 与 settings.cfg_biz_scene / cfg_dict_*。

USE `polaris_asset`;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_use` ADD COLUMN `kind` varchar(16) NOT NULL DEFAULT ''领用'' COMMENT ''领用/借用；借用必须填预计归还日期'' AFTER `use_date`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_use' AND COLUMN_NAME = 'kind');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_use` ADD COLUMN `expect_return_date` varchar(20) NOT NULL DEFAULT '''' COMMENT ''预计归还日期'' AFTER `kind`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_use' AND COLUMN_NAME = 'expect_return_date');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_use` ADD COLUMN `purpose` varchar(500) NOT NULL DEFAULT '''' COMMENT ''用途'' AFTER `expect_return_date`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_use' AND COLUMN_NAME = 'purpose');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE `ast_use` ADD COLUMN `remark` varchar(500) NOT NULL DEFAULT '''' COMMENT ''备注'' AFTER `purpose`',
    'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ast_use' AND COLUMN_NAME = 'remark');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 存量 E2E 领用单：类型归一为领用，预计归还给展示用日期，用途标注来源；不改动业务状态。
UPDATE `ast_use`
SET `kind` = CASE WHEN `kind` IS NULL OR `kind` = '' THEN '领用' ELSE `kind` END,
    `expect_return_date` = CASE WHEN `expect_return_date` IS NULL OR `expect_return_date` = '' THEN '2026-12-31' ELSE `expect_return_date` END,
    `purpose` = CASE WHEN `purpose` IS NULL OR `purpose` = '' THEN 'E2E 测试领用' ELSE `purpose` END
WHERE `deleted` = 0
  AND (`kind` IS NULL OR `kind` = '' OR `expect_return_date` IS NULL OR `expect_return_date` = ''
       OR `purpose` IS NULL OR `purpose` = '');

-- 字典值域：领用类型
INSERT IGNORE INTO `settings`.`cfg_dict_type` (`id`,`code`,`name`,`app_code`,`remark`,`built_in`,`status`,`deleted`)
VALUES (2128906000000000001, 'asset.use.kind', '资产领用类型', 'asset', '领用类型值域，借用必须填预计归还日期', 0, 1, 0);
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`,`type_code`,`value`,`label`,`sort`,`status`,`remark`,`built_in`,`deleted`)
VALUES (2128906000000000011, 'asset.use.kind', '领用', '领用', 1, 1, '长期领用，无需预计归还', 0, 0),
       (2128906000000000012, 'asset.use.kind', '借用', '借用', 2, 1, '临时借用，预计归还日期必填', 0, 0);

-- 审批快照字段同步：form_schema / field_schema 与新建领用单表单同口径
UPDATE `settings`.`cfg_biz_scene`
SET `form_schema` = '[{"code":"useId","name":"领用单","dataType":"STRING"},{"code":"no","name":"领用单号","dataType":"STRING"},{"code":"assetNo","name":"资产编号","dataType":"STRING"},{"code":"assetName","name":"资产名称","dataType":"STRING"},{"code":"applicant","name":"申请人","dataType":"STRING"},{"code":"dept","name":"归属部门","dataType":"ORG"},{"code":"kind","name":"领用类型","dataType":"STRING"},{"code":"useDate","name":"领用日期","dataType":"STRING"},{"code":"expectReturnDate","name":"预计归还日期","dataType":"STRING"},{"code":"purpose","name":"用途","dataType":"STRING"},{"code":"remark","name":"备注","dataType":"STRING"}]',
    `field_schema` = '[{"code":"no","name":"领用单号","source":"FORM","format":"text"},{"code":"assetName","name":"资产名称","source":"FORM","format":"text"},{"code":"kind","name":"领用类型","source":"FORM","format":"text"},{"code":"useDate","name":"领用日期","source":"FORM","format":"text"},{"code":"expectReturnDate","name":"预计归还日期","source":"FORM","format":"text"},{"code":"purpose","name":"用途","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"remark","name":"备注","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]'
WHERE `biz_type` = 'asset.use.approve' AND `deleted` = 0
  AND `form_schema` NOT LIKE '%expectReturnDate%';
