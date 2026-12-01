-- 137：wiki 概览/统计/知识管理查询性能优化索引
-- 背景：知识量到 1 万+ 后，概览热门/最近与统计报表需要按 visibility+status 过滤并排序，
--       现有 idx_wiki_article_status 只包含 (status, visibility, deleted)，排序字段不在索引里，出现 filesort。
-- 说明：MySQL 5.7 不支持 ADD INDEX IF NOT EXISTS，统一用 information_schema 判断后动态执行，可重复运行。
-- 执行库：任意有 information_schema 读权限的账号；脚本内均带显式库名 polaris_wiki。

-- 变更前索引快照（留存对比）
DROP TABLE IF EXISTS polaris_wiki.bak_137_indexes_snapshot;
CREATE TABLE polaris_wiki.bak_137_indexes_snapshot AS
SELECT TABLE_SCHEMA, TABLE_NAME, INDEX_NAME, COLUMN_NAME, SEQ_IN_INDEX
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article'
ORDER BY INDEX_NAME, SEQ_IN_INDEX;

-- 最近更新：visibility + status 过滤后按 updated_at 倒序取前 N
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD KEY idx_wiki_article_vis_updated (visibility, status, updated_at, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND INDEX_NAME = 'idx_wiki_article_vis_updated');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 热门知识：visibility + status 过滤后按 view_count 倒序取前 N
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD KEY idx_wiki_article_vis_views (visibility, status, view_count, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND INDEX_NAME = 'idx_wiki_article_vis_views');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 授权知识列表与统计的 org_code 前缀过滤
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD KEY idx_wiki_article_vis_org (visibility, status, org_code, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND INDEX_NAME = 'idx_wiki_article_vis_org');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 统计趋势按创建时间聚合
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD KEY idx_wiki_article_status_created (status, created_at, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND INDEX_NAME = 'idx_wiki_article_status_created');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 公开知识按目录过滤 + 更新时间排序
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD KEY idx_wiki_article_dir_updated (dir_id, visibility, status, updated_at, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND INDEX_NAME = 'idx_wiki_article_dir_updated');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 分类筛选与贡献榜聚合
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD KEY idx_wiki_article_category_status (category, visibility, status, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND INDEX_NAME = 'idx_wiki_article_category_status');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_wiki.wiki_article ADD KEY idx_wiki_article_author (author_name, owner_dept, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article' AND INDEX_NAME = 'idx_wiki_article_author');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 变更后索引快照
DROP TABLE IF EXISTS polaris_wiki.bak_137_indexes_after;
CREATE TABLE polaris_wiki.bak_137_indexes_after AS
SELECT TABLE_SCHEMA, TABLE_NAME, INDEX_NAME, COLUMN_NAME, SEQ_IN_INDEX
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = 'polaris_wiki' AND TABLE_NAME = 'wiki_article'
ORDER BY INDEX_NAME, SEQ_IN_INDEX;
