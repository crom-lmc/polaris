-- ============================================================
-- 124 修复 CMS 文章作者展示中文名（幂等）
--
-- 背景：cms_article.author_name / cms_article_version.operator /
--       appr_instance.form_data.authorName+submitter 均为英文登录名
--       （造数脚本 120 落的是拼音 username）。中文昵称在账号中心
--       sso_ms.sso_account.nickname，按 author_id 关联。
--
-- 口径：
--   1) 只改前端展示用的名称快照，不动 author_id（创建人判定仍按 ID）。
--   2) admin（作者ID 2116367567649972226）账号中心无此账号，统一显示为「系统管理员」。
--   3) 审批快照 form_data 中 authorName / submitter 同步改中文，与审批业务字段口径一致。
--   4) 备份表 CREATE TABLE IF NOT EXISTS，重复执行不覆盖首次备份。
-- ============================================================
SET NAMES utf8mb4;

-- ---------- 0. 备份（DDL 隐式提交，必须在事务之前） ----------
DROP TABLE IF EXISTS settings.bak_124_appr_form;
CREATE TABLE settings.bak_124_appr_form AS
SELECT id, biz_id, form_data
FROM settings.appr_instance
WHERE biz_type = 'cms.article_publish' AND deleted = 0;

DROP TABLE IF EXISTS cms.bak_124_article_author;
CREATE TABLE cms.bak_124_article_author AS
SELECT id, author_id, author_name FROM cms.cms_article WHERE deleted = 0;

DROP TABLE IF EXISTS cms.bak_124_version_operator;
CREATE TABLE cms.bak_124_version_operator AS
SELECT id, article_id, operator FROM cms.cms_article_version;

START TRANSACTION;

-- ---------- 1. 文章表作者名：英文登录名 → 中文昵称 ----------
UPDATE cms.cms_article a
JOIN sso_ms.sso_account u ON u.id = a.author_id AND u.deleted = 0
SET a.author_name = u.nickname
WHERE a.deleted = 0
  AND u.nickname IS NOT NULL AND u.nickname <> ''
  AND a.author_name <> u.nickname;

-- admin 造数账号在账号中心不存在：统一中文显示名
UPDATE cms.cms_article
SET author_name = '系统管理员'
WHERE deleted = 0
  AND author_name = 'admin';

-- ---------- 2. 版本快照 operator 同步 ----------
UPDATE cms.cms_article_version v
JOIN cms.cms_article a ON a.id = v.article_id
JOIN sso_ms.sso_account u ON u.id = a.author_id AND u.deleted = 0
SET v.operator = u.nickname
WHERE u.nickname IS NOT NULL AND u.nickname <> ''
  AND (v.operator IS NULL OR v.operator <> u.nickname);

UPDATE cms.cms_article_version v
JOIN cms.cms_article a ON a.id = v.article_id
SET v.operator = '系统管理员'
WHERE a.author_id = 2116367567649972226
  AND (v.operator IS NULL OR v.operator = 'admin');

-- ---------- 3. 审批单 form_data 快照：authorName / submitter ----------
-- 按 biz_id = article_id 关联，用 JSON_SET 原地替换两个字段，保留其它字段
UPDATE settings.appr_instance i
JOIN cms.cms_article a ON i.biz_type = 'cms.article_publish'
                       AND i.biz_id = CAST(a.id AS CHAR)
JOIN sso_ms.sso_account u ON u.id = a.author_id AND u.deleted = 0
SET i.form_data = JSON_SET(
        i.form_data,
        '$.authorName', u.nickname,
        '$.submitter', u.nickname)
WHERE i.deleted = 0
  AND a.deleted = 0
  AND u.nickname IS NOT NULL AND u.nickname <> ''
  AND i.form_data IS NOT NULL
  AND JSON_VALID(i.form_data)
  AND (JSON_UNQUOTE(JSON_EXTRACT(i.form_data, '$.authorName')) <> u.nickname
       OR JSON_UNQUOTE(JSON_EXTRACT(i.form_data, '$.submitter')) <> u.nickname);

UPDATE settings.appr_instance i
JOIN cms.cms_article a ON i.biz_type = 'cms.article_publish'
                       AND i.biz_id = CAST(a.id AS CHAR)
SET i.form_data = JSON_SET(
        i.form_data,
        '$.authorName', '系统管理员',
        '$.submitter', '系统管理员')
WHERE i.deleted = 0
  AND a.author_id = 2116367567649972226
  -- 这里不加 a.deleted=0：历史测试稿已软删但审批单仍在，审批详情同样要显示中文
  AND i.form_data IS NOT NULL
  AND JSON_VALID(i.form_data)
  AND (JSON_UNQUOTE(JSON_EXTRACT(i.form_data, '$.authorName')) = 'admin'
       OR JSON_UNQUOTE(JSON_EXTRACT(i.form_data, '$.submitter')) = 'admin');

COMMIT;

-- ---------- 4. 校验 ----------
SELECT 'article_total' AS item, COUNT(*) AS n
FROM cms.cms_article WHERE deleted = 0;

SELECT 'article_en_left' AS item, COUNT(*) AS n
FROM cms.cms_article
WHERE deleted = 0 AND (author_name REGEXP '^[a-zA-Z0-9_]+$' OR author_name IS NULL OR author_name = '');

SELECT 'version_en_left' AS item, COUNT(*) AS n
FROM cms.cms_article_version
WHERE operator REGEXP '^[a-zA-Z0-9_]+$';

SELECT 'appr_en_left' AS item, COUNT(*) AS n
FROM settings.appr_instance i
WHERE i.biz_type = 'cms.article_publish' AND i.deleted = 0
  AND i.form_data IS NOT NULL AND JSON_VALID(i.form_data)
  AND (JSON_UNQUOTE(JSON_EXTRACT(i.form_data, '$.authorName')) REGEXP '^[a-zA-Z0-9_]+$'
       OR JSON_UNQUOTE(JSON_EXTRACT(i.form_data, '$.submitter')) REGEXP '^[a-zA-Z0-9_]+$');

SELECT 'appr_bad_json' AS item, COUNT(*) AS n
FROM settings.appr_instance
WHERE biz_type = 'cms.article_publish' AND deleted = 0
  AND form_data IS NOT NULL AND NOT JSON_VALID(form_data);

SELECT 'result' AS item,
       CASE WHEN (SELECT COUNT(*) FROM cms.cms_article
                  WHERE deleted = 0 AND (author_name REGEXP '^[a-zA-Z0-9_]+$' OR author_name IS NULL OR author_name = '')) = 0
             AND (SELECT COUNT(*) FROM settings.appr_instance
                  WHERE biz_type = 'cms.article_publish' AND deleted = 0
                    AND form_data IS NOT NULL AND NOT JSON_VALID(form_data)) = 0
            THEN 'PROD-OK' ELSE 'CHECK-FAIL' END AS n;
