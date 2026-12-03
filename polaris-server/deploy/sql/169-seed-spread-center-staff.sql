-- 169-seed-spread-center-staff.sql
-- 有下级节点的父部门本级只保留负责人，其余人员按岗位分散到非服务台子部门。
-- 财务中心本级 5 人（会计/出纳/财务专员）→ 会计核算部/资金管理部/预算管理部；
-- 人力资源中心本级 3 人（人事/招聘/薪酬专员）→ 员工关系部/招聘配置部/薪酬绩效部。
-- 同步 ehr_employee.org_code/org_id、sso_account.data_scope_org_code、
-- ehr_attendance_daily/month、ehr_leave_quota、wiki_article 的部门编码，不改历史审批表单快照。
-- 幂等：固定员工 ID，先备份再 UPDATE 固定 ID。
-- 执行库：ehr / sso_ms / polaris_wiki，106 MySQL 5.7，中文 SQL 使用 --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE ehr;

CREATE TABLE IF NOT EXISTS ehr.bak_169_employee LIKE ehr.ehr_employee;
INSERT IGNORE INTO ehr.bak_169_employee
  SELECT * FROM ehr.ehr_employee WHERE id IN (
    7200000000000010002,7200000000000010003,7200000000000010004,7200000000000010005,7200000000000010006,
    7200000000000010007,7200000000000010008,7200000000000010009);
CREATE TABLE IF NOT EXISTS sso_ms.bak_169_account LIKE sso_ms.sso_account;
INSERT IGNORE INTO sso_ms.bak_169_account
  SELECT * FROM sso_ms.sso_account WHERE id IN (
    7200000000000000002,7200000000000000003,7200000000000000004,7200000000000000005,7200000000000000006,
    7200000000000000007,7200000000000000008,7200000000000000009);
CREATE TABLE IF NOT EXISTS ehr.bak_169_attendance_daily LIKE ehr_attendance_daily;
INSERT IGNORE INTO ehr.bak_169_attendance_daily
  SELECT d.* FROM ehr_attendance_daily d JOIN ehr.bak_169_employee e ON e.id=d.employee_id;
CREATE TABLE IF NOT EXISTS ehr.bak_169_attendance_month LIKE ehr_attendance_month;
INSERT IGNORE INTO ehr.bak_169_attendance_month
  SELECT m.* FROM ehr_attendance_month m JOIN ehr.bak_169_employee e ON e.id=m.employee_id;
CREATE TABLE IF NOT EXISTS ehr.bak_169_leave_quota LIKE ehr_leave_quota;
INSERT IGNORE INTO ehr.bak_169_leave_quota
  SELECT q.* FROM ehr_leave_quota q JOIN ehr.bak_169_employee e ON e.id=q.employee_id;
CREATE TABLE IF NOT EXISTS polaris_wiki.bak_169_article LIKE polaris_wiki.wiki_article;
INSERT IGNORE INTO polaris_wiki.bak_169_article
  SELECT a.* FROM polaris_wiki.wiki_article a
  WHERE a.author_id IN (7200000000000000002,7200000000000000003,7200000000000000004,7200000000000000005,
                        7200000000000000006,7200000000000000007,7200000000000000008,7200000000000000009);

DROP TEMPORARY TABLE IF EXISTS tmp169_move;
CREATE TEMPORARY TABLE tmp169_move (
  employee_id BIGINT NOT NULL PRIMARY KEY,
  account_id BIGINT NOT NULL,
  org_code VARCHAR(32) NOT NULL,
  old_org_name VARCHAR(64) NOT NULL,
  new_org_name VARCHAR(64) NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp169_move (employee_id, account_id, org_code, old_org_name, new_org_name) VALUES
  (7200000000000010002,7200000000000000002,'XC000100030001','财务中心','会计核算部'),
  (7200000000000010003,7200000000000000003,'XC000100030002','财务中心','资金管理部'),
  (7200000000000010004,7200000000000000004,'XC000100030004','财务中心','预算管理部'),
  (7200000000000010005,7200000000000000005,'XC000100030001','财务中心','会计核算部'),
  (7200000000000010006,7200000000000000006,'XC000100030002','财务中心','资金管理部'),
  (7200000000000010007,7200000000000000007,'XC000100040003','人力资源中心','员工关系部'),
  (7200000000000010008,7200000000000000008,'XC000100040001','人力资源中心','招聘配置部'),
  (7200000000000010009,7200000000000000009,'XC000100040002','人力资源中心','薪酬绩效部');

UPDATE ehr_employee e
JOIN tmp169_move m ON m.employee_id = e.id
JOIN ehr_org_node o ON o.code = m.org_code AND o.deleted = 0
SET e.org_id = o.id, e.org_code = m.org_code, e.updated_at = NOW()
WHERE e.deleted = 0;

UPDATE sso_ms.sso_account a
JOIN tmp169_move m ON m.account_id = a.id
SET a.data_scope_org_code = m.org_code, a.updated_at = NOW()
WHERE a.deleted = 0;

UPDATE ehr_attendance_daily d
JOIN tmp169_move m ON m.employee_id = d.employee_id
SET d.org_code = m.org_code, d.updated_at = NOW();

UPDATE ehr_attendance_month mo
JOIN tmp169_move m ON m.employee_id = mo.employee_id
SET mo.org_code = m.org_code, mo.updated_at = NOW();

UPDATE ehr_leave_quota q
JOIN tmp169_move m ON m.employee_id = q.employee_id
SET q.org_code = m.org_code, q.updated_at = NOW();

UPDATE polaris_wiki.wiki_article a
JOIN tmp169_move m ON m.account_id = a.author_id
SET a.org_code = m.org_code,
    a.space_name = m.new_org_name,
    a.owner_dept = m.new_org_name,
    a.tags = REPLACE(a.tags, m.old_org_name, m.new_org_name),
    a.updated_at = NOW()
WHERE a.id BETWEEN 2910000000000000001 AND 2910000000000099999;

SELECT 'moved_employee' item, COUNT(*) cnt
FROM ehr_employee e JOIN tmp169_move m ON m.employee_id=e.id WHERE e.org_code=m.org_code;
SELECT 'finance_center_direct' item, COUNT(*) cnt
FROM ehr_employee WHERE org_code='XC00010003' AND deleted=0 AND status IN (30,40);
SELECT 'hr_center_direct' item, COUNT(*) cnt
FROM ehr_employee WHERE org_code='XC00010004' AND deleted=0 AND status IN (30,40);
SELECT 'service_desk_total' item, COUNT(*) cnt
FROM ehr_employee e JOIN ehr_org_node o ON o.code=e.org_code AND o.deleted=0
WHERE o.name='服务台' AND e.deleted=0 AND e.status IN (30,40);
SELECT 'result' item, 'PROD-OK' status;
