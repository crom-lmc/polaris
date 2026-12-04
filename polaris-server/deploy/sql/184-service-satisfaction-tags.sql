-- ============================================================================
-- 184 - 服务台满意度评价：新增多选标签
--
-- 背景：评价原来只有 1~5 星 + 自由评语，无法量化「回复及时 / 专业」等
--       服务质量维度。本次给 svc_satisfaction 增加 tags 列（英文逗号分隔），
--       标签候选项走 settings 字典 service.satisfaction_tag，前端多选提交。
--
-- 幂等：ADD COLUMN 用 information_schema 条件判断；字典类型/项用 INSERT IGNORE。
-- 备份：ALTER 前备份 svc_satisfaction 整表。
-- 执行库：polaris_service（加列）、settings（字典）。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 184-service-satisfaction-tags.sql
-- 生效：需重启 service（209）与 settings（106 公开字典白名单）。
-- ============================================================================

-- ---------- 1. svc_satisfaction 增加 tags 列 ----------
USE polaris_service;

CREATE TABLE IF NOT EXISTS `bak_184_svc_satisfaction` AS SELECT * FROM `svc_satisfaction` WHERE 1=0;

-- 重跑兼容：若备份表是本次失败前（tags 加列之前）创建的，先补齐同构列，避免 INSERT ... SELECT * 列数不匹配。
SET @bak_tag_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA='polaris_service' AND TABLE_NAME='bak_184_svc_satisfaction' AND COLUMN_NAME='tags');
SET @bak_sql = IF(@bak_tag_exists = 0,
  'ALTER TABLE `polaris_service`.`bak_184_svc_satisfaction` ADD COLUMN `tags` varchar(255) NOT NULL DEFAULT '''' COMMENT ''满意度标签，英文逗号分隔'' AFTER `comment`',
  'SELECT ''bak tags column already exists, skip'' AS msg');
PREPARE bak_stmt FROM @bak_sql;
EXECUTE bak_stmt;
DEALLOCATE PREPARE bak_stmt;

INSERT INTO `bak_184_svc_satisfaction`
SELECT s.* FROM `svc_satisfaction` s
 WHERE NOT EXISTS (SELECT 1 FROM `bak_184_svc_satisfaction` b WHERE b.`id` = s.`id`);

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA='polaris_service' AND TABLE_NAME='svc_satisfaction' AND COLUMN_NAME='tags');
SET @sql = IF(@col_exists = 0,
  'ALTER TABLE `polaris_service`.`svc_satisfaction` ADD COLUMN `tags` varchar(255) NOT NULL DEFAULT '''' COMMENT ''满意度标签，英文逗号分隔'' AFTER `comment`',
  'SELECT ''tags column already exists, skip'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------- 2. 标签候选字典 ----------
USE settings;

INSERT IGNORE INTO `cfg_dict_type`
  (`id`,`code`,`name`,`app_code`,`remark`,`built_in`,`status`,`deleted`,`created_at`,`updated_at`)
VALUES
  (2026120400000001801,'service.satisfaction_tag','满意度评价标签','service',
   '服务台满意度评价可多选标签',1,1,0,NOW(),NOW());

-- value 即落库字符串；label 为展示名。sort 小的在前。
INSERT IGNORE INTO `cfg_dict_item`
  (`id`,`type_code`,`value`,`label`,`sort`,`status`,`remark`,`built_in`,`deleted`,`created_at`,`updated_at`)
VALUES
  (2026120400000001811,'service.satisfaction_tag','回复及时','回复及时',10,1,'响应速度快',1,0,NOW(),NOW()),
  (2026120400000001812,'service.satisfaction_tag','专业高效','专业高效',20,1,'处理专业、解决有效',1,0,NOW(),NOW()),
  (2026120400000001813,'service.satisfaction_tag','态度友好','态度友好',30,1,'服务态度好',1,0,NOW(),NOW()),
  (2026120400000001814,'service.satisfaction_tag','解答清晰','解答清晰',40,1,'说明清楚易懂',1,0,NOW(),NOW()),
  (2026120400000001815,'service.satisfaction_tag','解决彻底','解决彻底',50,1,'问题一次解决',1,0,NOW(),NOW()),
  (2026120400000001816,'service.satisfaction_tag','跟进到位','跟进到位',60,1,'主动反馈进度',1,0,NOW(),NOW());

-- ---------- 验证 ----------
SELECT '--- svc_satisfaction tags 列 ---' AS result;
SELECT COLUMN_NAME, COLUMN_TYPE, COLUMN_DEFAULT FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA='polaris_service' AND TABLE_NAME='svc_satisfaction' AND COLUMN_NAME='tags';

SELECT '--- 满意度标签字典 ---' AS result;
SELECT i.`value`, i.`label`, i.`sort`, i.`status` FROM settings.`cfg_dict_item` i
 WHERE i.`type_code`='service.satisfaction_tag' AND i.`deleted`=0
 ORDER BY i.`sort`, i.`id`;
