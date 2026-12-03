-- 161-seed-flatten-parent-org-members.sql
-- 组织口径：凡是有下级节点的组织，直属人员只保留负责人；其余人员迁到该节点的叶子下级部门。
-- 执行库：ehr（组织/员工）+ sso_ms（账号），106 MySQL 5.7。中文 SQL 使用 --default-character-set=utf8mb4。
-- 幂等：按固定员工 ID 精确 UPDATE，重复执行结果不变；不新增组织、不调整 headcount（只改变人员归属）。

SET NAMES utf8mb4;
USE ehr;

DROP TEMPORARY TABLE IF EXISTS tmp161_move;
CREATE TEMPORARY TABLE tmp161_move (
  emp_id BIGINT NOT NULL PRIMARY KEY,
  target_org_id BIGINT NOT NULL
) ENGINE=InnoDB;

-- 迁移映射：员工 ID -> 目标叶子部门 ID（按岗位/职能就近分配）。
INSERT INTO tmp161_move (emp_id, target_org_id) VALUES
  -- 星辰科技（西安）有限公司：保留李桂霞，其余到产品部 / 市场部 / 服务台
  (2300000000000000043, 2116787732598468609),
  (2300000000000000048, 2910000000000000001),
  (2300000000000000053, 2116787732858515457),
  -- 星辰科技（北京）有限公司：保留谢杰明
  (2300000000000000138, 2910000000000000003),
  (2300000000000000143, 2400000000000000005),
  -- 财务中心：保留曾洋伟
  (2300000000000000173, 2118305688633372673),
  (2300000000000000178, 2118305688570458113),
  (2300000000000000183, 2118305688570458113),
  (2300000000000000188, 2118305688700481538),
  (2300000000000000193, 2118305688633372673),
  -- 人力资源中心：保留李明
  (2300000000000000203, 2118305689082163201),
  (2300000000000000208, 2118305689333821442),
  (2300000000000000213, 2118305689333821442),
  -- 星辰科技（上海）有限公司：保留吴欣
  (2300000000000000223, 2400000000000000008),
  (2300000000000000228, 2910000000000000002),
  -- 星辰科技（广州）有限公司：保留于强刚
  (2300000000000000263, 2400000000000000010),
  (2300000000000000268, 2400000000000000011),
  (2300000000000000273, 2400000000000000012),
  (2300000000000000278, 2910000000000000004),
  (2300000000000000283, 2400000000000000009),
  -- 西安研发部：保留谢强强
  (2120186243180294146, 2400000000000000002),
  (2300000000000000033, 2400000000000000001),
  (2300000000000000063, 2400000000000000003),
  (2300000000000000068, 2400000000000000001),
  -- 北京研发部：保留许华
  (2300000000000000153, 2400000000000000004),
  (2300000000000000158, 2400000000000000005),
  (2300000000000000163, 2400000000000000006),
  -- 广州研发部：保留周艳丽
  (2300000000000000293, 2400000000000000011),
  (2300000000000000298, 2400000000000000012),
  (2300000000000000303, 2400000000000000012),
  -- 上海研发部：保留吴强艳
  (2300000000000000238, 2400000000000000007),
  (2300000000000000243, 2400000000000000008),
  (2300000000000000248, 2400000000000000007),
  (2300000000000000253, 2400000000000000008);

-- 备份：只备份本次涉及的员工与账号。
CREATE TABLE IF NOT EXISTS ehr.bak_161_employee AS SELECT * FROM ehr.ehr_employee WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS sso_ms.bak_161_account AS SELECT * FROM sso_ms.sso_account WHERE 1 = 0;
INSERT IGNORE INTO ehr.bak_161_employee
  SELECT e.* FROM ehr.ehr_employee e JOIN tmp161_move m ON m.emp_id = e.id;
INSERT IGNORE INTO sso_ms.bak_161_account
  SELECT a.* FROM sso_ms.sso_account a
  JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0
  JOIN tmp161_move m ON m.emp_id = e.id;

-- 备份表由 SELECT * 建表，无唯一键；临时加自增行号删除重复快照（MySQL 5.7 only_full_group_by 兼容）。
ALTER TABLE ehr.bak_161_employee ADD COLUMN _dedup_row BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY;
DELETE b FROM ehr.bak_161_employee b
JOIN (SELECT id, MIN(_dedup_row) AS keep_row FROM ehr.bak_161_employee GROUP BY id) k
  ON k.id = b.id AND b._dedup_row > k.keep_row;
ALTER TABLE ehr.bak_161_employee DROP COLUMN _dedup_row;
ALTER TABLE sso_ms.bak_161_account ADD COLUMN _dedup_row BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY;
DELETE b FROM sso_ms.bak_161_account b
JOIN (SELECT id, MIN(_dedup_row) AS keep_row FROM sso_ms.bak_161_account GROUP BY id) k
  ON k.id = b.id AND b._dedup_row > k.keep_row;
ALTER TABLE sso_ms.bak_161_account DROP COLUMN _dedup_row;

-- 1. 迁移员工组织归属。
UPDATE ehr.ehr_employee e
JOIN tmp161_move m ON m.emp_id = e.id
JOIN ehr.ehr_org_node o ON o.id = m.target_org_id AND o.deleted = 0
SET e.org_id = o.id, e.org_code = o.code, e.updated_at = NOW()
WHERE e.deleted = 0;

-- 2. 同步账号数据范围。
UPDATE sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0
JOIN tmp161_move m ON m.emp_id = e.id
JOIN ehr.ehr_org_node o ON o.id = m.target_org_id AND o.deleted = 0
SET a.data_scope_org_code = o.code, a.updated_at = NOW()
WHERE a.deleted = 0
  -- wanghaoran 保留集团级数据范围（演示/管理口径），否则组织树只剩其所在项目链。
  AND a.id <> 2119703016825098241;
UPDATE sso_ms.sso_account a
JOIN sso_ms.bak_161_account b ON b.id = a.id
SET a.data_scope_org_code = b.data_scope_org_code, a.updated_at = NOW()
WHERE a.id = 2119703016825098241 AND a.deleted = 0;

-- 校验：仍有下级节点却挂着非负责人直属员工的父节点必须为 0；账号范围不一致必须为 0。
SELECT 'parent_with_nonleader' AS item, COUNT(*) AS cnt
FROM ehr_org_node p
WHERE p.deleted = 0
  AND EXISTS (SELECT 1 FROM ehr_org_node c WHERE c.parent_id = p.id AND c.deleted = 0)
  AND EXISTS (
    SELECT 1 FROM ehr_employee e
    WHERE e.org_id = p.id AND e.deleted = 0 AND e.id <> p.leader_employee_id
  );
SELECT 'scope_mismatch' AS item, COUNT(*) AS cnt
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0
JOIN tmp161_move m ON m.emp_id = e.id
JOIN ehr.ehr_org_node o ON o.id = m.target_org_id AND o.deleted = 0
WHERE a.deleted = 0 AND a.id <> 2119703016825098241 AND a.data_scope_org_code <> o.code;
SELECT 'moved_employees' AS item, COUNT(*) AS cnt
FROM ehr.ehr_employee e
JOIN tmp161_move m ON m.emp_id = e.id
JOIN ehr.ehr_org_node o ON o.id = m.target_org_id AND o.deleted = 0
WHERE e.deleted = 0 AND e.org_id = o.id AND e.org_code = o.code;
