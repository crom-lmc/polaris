-- 160-seed-president-office-org.sql
-- 新增集团直属「总裁办」部门，并把集团直属 5 名员工中除吴刚娜外的 4 人迁入。
-- 执行库：ehr（组织/员工）+ sso_ms（账号），106 MySQL 5.7。中文 SQL 使用 --default-character-set=utf8mb4。
-- 幂等：固定组织 ID 2910000000000000006 / 编码 XC00010011；重复执行不新增重复部门、不重复变更。

SET NAMES utf8mb4;
USE ehr;

-- 备份：只备份本次涉及行，便于回滚。
CREATE TABLE IF NOT EXISTS ehr.bak_160_org_node AS SELECT * FROM ehr.ehr_org_node WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_160_employee AS SELECT * FROM ehr.ehr_employee WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS sso_ms.bak_160_account AS SELECT * FROM sso_ms.sso_account WHERE 1 = 0;
INSERT IGNORE INTO ehr.bak_160_org_node
  SELECT * FROM ehr.ehr_org_node WHERE id = 2910000000000000006 OR name = '总裁办';
INSERT IGNORE INTO ehr.bak_160_employee
  SELECT * FROM ehr.ehr_employee
  WHERE id IN (2300000000000000018, 2300000000000000023, 2300000000000000028, 7000000000000000002);
INSERT IGNORE INTO sso_ms.bak_160_account
  SELECT * FROM sso_ms.sso_account
  WHERE id IN (2500000000000000002, 2500000000000000003, 2500000000000000004, 7000000000000000001);

-- 备份表由 SELECT * 建表，无唯一键；临时加自增行号删除重复快照（MySQL 5.7 only_full_group_by 兼容）。
ALTER TABLE ehr.bak_160_org_node ADD COLUMN _dedup_row BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY;
DELETE b FROM ehr.bak_160_org_node b
JOIN (SELECT id, MIN(_dedup_row) AS keep_row FROM ehr.bak_160_org_node GROUP BY id) k
  ON k.id = b.id AND b._dedup_row > k.keep_row;
ALTER TABLE ehr.bak_160_org_node DROP COLUMN _dedup_row;
ALTER TABLE ehr.bak_160_employee ADD COLUMN _dedup_row BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY;
DELETE b FROM ehr.bak_160_employee b
JOIN (SELECT id, MIN(_dedup_row) AS keep_row FROM ehr.bak_160_employee GROUP BY id) k
  ON k.id = b.id AND b._dedup_row > k.keep_row;
ALTER TABLE ehr.bak_160_employee DROP COLUMN _dedup_row;
ALTER TABLE sso_ms.bak_160_account ADD COLUMN _dedup_row BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY;
DELETE b FROM sso_ms.bak_160_account b
JOIN (SELECT id, MIN(_dedup_row) AS keep_row FROM sso_ms.bak_160_account GROUP BY id) k
  ON k.id = b.id AND b._dedup_row > k.keep_row;
ALTER TABLE sso_ms.bak_160_account DROP COLUMN _dedup_row;

-- 1. 新增总裁办：挂在集团下，编制 4（从集团未分配编制中划出，集团总编制 312 不变）。
INSERT IGNORE INTO ehr.ehr_org_node
  (id, parent_id, type, code, name, short_name, leader, leader_employee_id,
   sort, status, depth, path, remark, headcount, deleted, created_at, updated_at)
SELECT
  2910000000000000006, p.id, 'DEPARTMENT', 'XC00010011', '总裁办', '总裁办',
  '吴刚娜', 2300000000000000013,
  0, 1, 2, CONCAT(p.path, '/', 2910000000000000006),
  '集团直属总裁办（造数）', 4, 0, NOW(), NOW()
FROM ehr.ehr_org_node p
WHERE p.id = 2116787731965128706
  AND p.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM ehr.ehr_org_node x
    WHERE x.id = 2910000000000000006 OR (x.name = '总裁办' AND x.deleted = 0)
  );

-- 2. 迁移员工：曹涛明 / 杜明超 / 程静涛 / 演示用户；吴刚娜保留在集团。
UPDATE ehr.ehr_employee e
JOIN ehr.ehr_org_node o ON o.id = 2910000000000000006 AND o.deleted = 0
SET e.org_id = o.id, e.org_code = o.code, e.updated_at = NOW()
WHERE e.deleted = 0
  AND e.org_id = 2116787731965128706
  AND e.id IN (2300000000000000018, 2300000000000000023, 2300000000000000028, 7000000000000000002);

-- 3. 同步账号数据范围到新部门编码。
UPDATE sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0
JOIN ehr.ehr_org_node o ON o.id = 2910000000000000006 AND o.deleted = 0
SET a.data_scope_org_code = o.code, a.updated_at = NOW()
WHERE a.deleted = 0
  AND e.id IN (2300000000000000018, 2300000000000000023, 2300000000000000028, 7000000000000000002);

-- 校验：集团直属 1 人（吴刚娜），总裁办 4 人，账号范围全部 XC00010011。
SELECT 'group_direct' AS item, COUNT(*) AS cnt
FROM ehr.ehr_employee
WHERE org_id = 2116787731965128706 AND deleted = 0;
SELECT 'president_office' AS item, COUNT(*) AS cnt
FROM ehr.ehr_employee
WHERE org_id = 2910000000000000006 AND deleted = 0;
SELECT 'scope_ok' AS item, COUNT(*) AS cnt
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0
WHERE e.org_id = 2910000000000000006
  AND a.data_scope_org_code = 'XC00010011'
  AND a.deleted = 0;
SELECT id, code, name, leader, leader_employee_id, headcount, parent_id, path
FROM ehr.ehr_org_node
WHERE id = 2910000000000000006 AND deleted = 0;
