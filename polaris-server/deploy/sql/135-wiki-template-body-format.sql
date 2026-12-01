-- 135：wiki 知识模板正文格式（富文本 / Markdown）
-- 背景：正文模板原先只能手写 HTML，业务人员无法维护。新增 body_format 声明模板正文格式，
--       RICH_TEXT（HTML，默认，兼容存量）/ MARKDOWN；前端按格式选用所见即所得编辑器维护。
-- 说明：MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS，统一用 information_schema 判断后动态执行，可重复运行。
-- 存量行 body_format 为 NULL，后端读取时按 RICH_TEXT 兜底，行为不变；此处一并回填 RICH_TEXT 便于维护。

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_template ADD COLUMN body_format varchar(20) NOT NULL DEFAULT ''RICH_TEXT'' COMMENT ''正文模板格式：RICH_TEXT/MARKDOWN'' AFTER body_template',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_template' AND COLUMN_NAME = 'body_format');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

UPDATE polaris_wiki.wiki_template SET body_format = 'RICH_TEXT'
WHERE body_format IS NULL OR body_format = '' OR body_format NOT IN ('RICH_TEXT', 'MARKDOWN');

SELECT COLUMN_NAME, COLUMN_TYPE, COLUMN_DEFAULT, COLUMN_COMMENT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_template' AND COLUMN_NAME = 'body_format';
