-- 134：wiki 知识模板正文套版（文档模板）
-- 背景：字段骨架只能生成「章节标题 + 段落」，无法表达收入证明、会议纪要这类成品文档排版。
-- 本脚本：wiki_template 增加 body_template（正文模板 HTML，用 {{字段}} 作占位符），
--         有值时优先按正文模板套版，无值时沿用原有章节汇总逻辑，存量模板不受影响。
-- 说明：MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS，统一用 information_schema 判断后动态执行，可重复运行。
-- 执行库：任意有 information_schema 读权限的账号；脚本内均带显式库名 polaris_wiki。

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_template ADD COLUMN body_template text COMMENT ''正文模板HTML，{{字段}}占位符'' AFTER fields_json',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_template' AND COLUMN_NAME = 'body_template');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT COLUMN_NAME, COLUMN_TYPE, COLUMN_COMMENT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_template' AND COLUMN_NAME = 'body_template';
