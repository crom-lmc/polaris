-- 133：wiki 历史版本快照支持模板骨架与回滚
-- 背景：历史版本只能查看元信息，且版本快照未保存模板名与章节输入；回滚时正文能恢复但骨架会漂移。
-- 本脚本：wiki_article_version 增加 template_name（模板名）与 skeleton_json（章节输入 JSON Map），
--         存量版本行两列留空，回滚时以当前文章的模板信息兜底，不臆造历史骨架。
-- 说明：MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS，统一用 information_schema 判断后动态执行，可重复运行。
-- 执行库：任意有 information_schema 读权限的账号；脚本内均带显式库名 polaris_wiki。

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article_version ADD COLUMN template_name varchar(100) NOT NULL DEFAULT '''' COMMENT ''知识模板名称快照'' AFTER summary_snapshot',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article_version' AND COLUMN_NAME = 'template_name');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article_version ADD COLUMN skeleton_json text COMMENT ''模板章节输入JSON快照'' AFTER template_name',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article_version' AND COLUMN_NAME = 'skeleton_json');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT COLUMN_NAME, COLUMN_TYPE, COLUMN_COMMENT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article_version'
  AND COLUMN_NAME IN ('template_name', 'skeleton_json')
ORDER BY ORDINAL_POSITION;
