-- 125 CMS 内容管理接入 org_code 数据权限（幂等）
-- 说明：代码侧已把 applyOrgScope 改成空范围 fail-closed，并给回收站/分类标签文章数补同口径过滤。
-- 本脚本只补历史空 org_code 与查询索引，不修改已有合法组织编码；纯数据/索引变更，无需重启应用。

-- 1) 先备份（CREATE TABLE IF NOT EXISTS 保证重跑不覆盖首次备份）
CREATE TABLE IF NOT EXISTS cms.bak_125_cms_article AS SELECT * FROM cms.cms_article;

-- 2) 历史空 org_code 按作者账号的数据范围根回填；已有合法值不动
UPDATE cms.cms_article a
JOIN sso_ms.sso_account u ON u.id = a.author_id
SET a.org_code = u.data_scope_org_code
WHERE (a.org_code IS NULL OR a.org_code = '')
  AND u.data_scope_org_code IS NOT NULL
  AND u.data_scope_org_code <> '';

-- 3) org_code 前缀过滤索引；MySQL 5.7 不支持 ADD KEY IF NOT EXISTS，用 information_schema 动态判断
SET @idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'cms' AND TABLE_NAME = 'cms_article' AND INDEX_NAME = 'idx_art_org'
);
SET @ddl = IF(@idx_exists = 0,
  'ALTER TABLE cms.cms_article ADD KEY idx_art_org (org_code)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4) 校验
SELECT 'article_total' AS metric, COUNT(*) AS cnt FROM cms.cms_article
UNION ALL
SELECT 'org_empty', COUNT(*) FROM cms.cms_article WHERE org_code IS NULL OR org_code = ''
UNION ALL
SELECT 'org_index', COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'cms' AND TABLE_NAME = 'cms_article' AND INDEX_NAME = 'idx_art_org';
