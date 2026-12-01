-- 132：wiki 知识模板骨架正式化
-- 背景：静态设计稿的「选模板 → 逐章节填写 → 汇总正文」在正式版只存了模板名，没有保存骨架输入，
--       编辑时无法回填；模板使用次数也没有随知识创建/换模板/删除真实增减。
-- 本脚本：wiki_article 增加 template_name（模板名）与 skeleton_json（章节输入 JSON Map），
--         并把存量知识按正文反推的模板名留空（历史数据不臆造骨架）。
-- 说明：MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS，统一用 information_schema 判断后动态执行，可重复运行。
-- 执行库：任意有 information_schema 读权限的账号；脚本内均带显式库名 polaris_wiki。

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD COLUMN template_name varchar(100) NOT NULL DEFAULT '''' COMMENT ''知识模板名称'' AFTER category',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND COLUMN_NAME = 'template_name');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD COLUMN skeleton_json text COMMENT ''模板章节输入JSON Map<String,String>'' AFTER template_name',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND COLUMN_NAME = 'skeleton_json');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SELECT COLUMN_NAME, COLUMN_TYPE, COLUMN_COMMENT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article'
  AND COLUMN_NAME IN ('template_name', 'skeleton_json')
ORDER BY ORDINAL_POSITION;
