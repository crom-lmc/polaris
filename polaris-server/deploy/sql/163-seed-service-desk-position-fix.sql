-- 163-seed-service-desk-position-fix.sql
-- 服务台人员职位修正：截图中四名服务台员工仍是「副总经理 / 人事经理」，统一改为「服务台专员」。
-- 执行库：ehr（员工）+ settings（职位主数据），106 MySQL 5.7。中文 SQL 使用 --default-character-set=utf8mb4。
-- 幂等：固定员工 ID + 按 name/code 判断，重复执行结果不变；只备份/更新涉及行，不改组织、账号、权限。

SET NAMES utf8mb4;

-- 备份：职位主数据与四名员工涉及行。
CREATE TABLE IF NOT EXISTS settings.bak_163_biz_position LIKE settings.biz_position;
INSERT IGNORE INTO settings.bak_163_biz_position
SELECT * FROM settings.biz_position
WHERE id = 12138
   OR code = 'SERVICE_DESK_SPECIALIST'
   OR name = '服务台专员';

CREATE TABLE IF NOT EXISTS ehr.bak_163_employee LIKE ehr.ehr_employee;
INSERT IGNORE INTO ehr.bak_163_employee
SELECT * FROM ehr.ehr_employee
WHERE id IN (2300000000000000138, 2300000000000000228, 2300000000000000278, 2300000000000000048);

-- 职位主数据：不存在则新建；存在则确保启用、未删除。
UPDATE settings.biz_position
SET status = 1, deleted = 0, updated_at = NOW()
WHERE code = 'SERVICE_DESK_SPECIALIST' OR name = '服务台专员';

INSERT IGNORE INTO settings.biz_position
  (id, code, name, sort, status, remark, category, built_in, deleted,
   created_at, updated_at, job_family, job_family_name, series, level_no, level_name)
SELECT 12138, 'SERVICE_DESK_SPECIALIST', '服务台专员', 501, 1, '服务台坐席专员（造数）', '服务类', 0, 0,
       NOW(), NOW(), 'SERVICE', '服务序列', 'P', 3, '专员'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM settings.biz_position
  WHERE code = 'SERVICE_DESK_SPECIALIST' OR name = '服务台专员'
);

-- 员工职位更新：只改截图红框内四人。
UPDATE ehr.ehr_employee e
JOIN settings.biz_position p ON p.name = '服务台专员' AND p.status = 1 AND p.deleted = 0
SET e.position = p.name, e.updated_at = NOW()
WHERE e.deleted = 0
  AND e.id IN (2300000000000000138, 2300000000000000228, 2300000000000000278, 2300000000000000048);

-- 校验：主数据启用且未删除；四人职位均为服务台专员。
SELECT 'position_master' AS item, id, code, name, sort, status, deleted,
       category, job_family, job_family_name, series, level_no, level_name
FROM settings.biz_position
WHERE code = 'SERVICE_DESK_SPECIALIST' OR name = '服务台专员'
ORDER BY id;

SELECT 'employee_position' AS item, e.id, e.emp_no, e.name, e.org_code, e.position
FROM ehr.ehr_employee e
WHERE e.id IN (2300000000000000138, 2300000000000000228, 2300000000000000278, 2300000000000000048)
ORDER BY FIELD(e.id, 2300000000000000138, 2300000000000000228, 2300000000000000278, 2300000000000000048);

SELECT 'target_mismatch' AS item, COUNT(*) AS cnt
FROM ehr.ehr_employee e
WHERE e.deleted = 0
  AND e.id IN (2300000000000000138, 2300000000000000228, 2300000000000000278, 2300000000000000048)
  AND e.position <> '服务台专员';
