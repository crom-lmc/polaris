-- 162-seed-update-president-office-positions.sql
-- 总裁办三人职位调整：按截图从上到下，曹涛明、杜明超 -> 副董事长；程静涛 -> 董事长助理。
-- 执行库：ehr（员工）+ settings（职位主数据），106 MySQL 5.7。中文 SQL 使用 --default-character-set=utf8mb4。
-- 幂等：固定 ID + 按 name/code 判断，重复执行结果不变；只备份/更新涉及行，不改组织、账号、权限。

SET NAMES utf8mb4;

-- 备份：职位主数据与三名员工涉及行。
CREATE TABLE IF NOT EXISTS settings.bak_162_biz_position LIKE settings.biz_position;
INSERT IGNORE INTO settings.bak_162_biz_position
SELECT * FROM settings.biz_position
WHERE id IN (12136, 12137)
   OR code IN ('M_DEPUTY_CHAIRMAN', 'M_CHAIRMAN_ASSISTANT')
   OR name IN ('副董事长', '董事长助理');

CREATE TABLE IF NOT EXISTS ehr.bak_162_employee LIKE ehr.ehr_employee;
INSERT IGNORE INTO ehr.bak_162_employee
SELECT * FROM ehr.ehr_employee
WHERE id IN (2300000000000000018, 2300000000000000023, 2300000000000000028);

-- 职位主数据：不存在则新建；存在则确保启用、未删除。
UPDATE settings.biz_position
SET status = 1, deleted = 0, updated_at = NOW()
WHERE code IN ('M_DEPUTY_CHAIRMAN', 'M_CHAIRMAN_ASSISTANT')
   OR name IN ('副董事长', '董事长助理');

INSERT IGNORE INTO settings.biz_position
  (id, code, name, sort, status, remark, category, built_in, deleted,
   created_at, updated_at, job_family, job_family_name, series, level_no, level_name)
SELECT 12136, 'M_DEPUTY_CHAIRMAN', '副董事长', 104, 1, '管理序列-副董事长（造数）', '管理类', 0, 0,
       NOW(), NOW(), 'MGMT', '管理序列', 'M', 3, '高管'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM settings.biz_position
  WHERE code = 'M_DEPUTY_CHAIRMAN' OR name = '副董事长'
);

INSERT IGNORE INTO settings.biz_position
  (id, code, name, sort, status, remark, category, built_in, deleted,
   created_at, updated_at, job_family, job_family_name, series, level_no, level_name)
SELECT 12137, 'M_CHAIRMAN_ASSISTANT', '董事长助理', 120, 1, '管理序列-董事长助理（造数）', '管理类', 0, 0,
       NOW(), NOW(), 'MGMT', '管理序列', 'M', 2, '总监'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM settings.biz_position
  WHERE code = 'M_CHAIRMAN_ASSISTANT' OR name = '董事长助理'
);

-- 员工职位更新：只更新截图红框内三人，演示用户保持原职位。
UPDATE ehr.ehr_employee e
JOIN settings.biz_position p ON p.name = '副董事长' AND p.status = 1 AND p.deleted = 0
SET e.position = p.name, e.updated_at = NOW()
WHERE e.deleted = 0
  AND e.id IN (2300000000000000018, 2300000000000000023);

UPDATE ehr.ehr_employee e
JOIN settings.biz_position p ON p.name = '董事长助理' AND p.status = 1 AND p.deleted = 0
SET e.position = p.name, e.updated_at = NOW()
WHERE e.deleted = 0
  AND e.id = 2300000000000000028;

-- 校验：主数据启用且未删除；三人职位与目标一致；演示用户未被误改。
SELECT 'position_master' AS item, id, code, name, sort, status, deleted,
       job_family, job_family_name, series, level_no, level_name
FROM settings.biz_position
WHERE code IN ('M_DEPUTY_CHAIRMAN', 'M_CHAIRMAN_ASSISTANT') OR name IN ('副董事长', '董事长助理')
ORDER BY id;

SELECT 'employee_position' AS item, e.id, e.name, e.org_code, e.position
FROM ehr.ehr_employee e
WHERE e.id IN (2300000000000000018, 2300000000000000023, 2300000000000000028, 7000000000000000002)
ORDER BY FIELD(e.id, 2300000000000000018, 2300000000000000023, 2300000000000000028, 7000000000000000002);

SELECT 'target_mismatch' AS item, COUNT(*) AS cnt
FROM ehr.ehr_employee e
WHERE e.deleted = 0
  AND (
    (e.id IN (2300000000000000018, 2300000000000000023) AND e.position <> '副董事长')
    OR (e.id = 2300000000000000028 AND e.position <> '董事长助理')
    OR (e.id = 7000000000000000002 AND e.position <> '演示专员')
  );
