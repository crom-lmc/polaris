-- 157-seed-service-desk-org-leader.sql
-- 为 154 段新建的 5 个服务台部门指定负责人（幂等）。
-- 背景：154 段初版组织节点未写 leader / leader_employee_id，线上 5 个部门负责人为空；
--       本脚本补齐，同时 154 源文件已同步写入负责人，从头执行无需本脚本。
-- 口径：与线上 ehr_org_node 一致——leader 存员工姓名(varchar64)、leader_employee_id 存员工ID(bigint)。
--       每个部门指定首位服务台专员为负责人：
--       西安->赵鹏飞 / 上海->孙浩然 / 北京->周明远 / 广州->郑思颖 / 人力资源中心->冯静怡。
-- 幂等：按固定组织 ID 更新，重复执行结果一致；先备份。
-- 执行库：ehr，106 MySQL 5.7。中文 SQL --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE ehr;

CREATE TABLE IF NOT EXISTS bak_157_org_leader AS SELECT * FROM ehr_org_node WHERE 1 = 0;
INSERT IGNORE INTO bak_157_org_leader SELECT * FROM ehr_org_node WHERE id BETWEEN 2910000000000000000 AND 2910000000000000999;

DROP TEMPORARY TABLE IF EXISTS tmp157_leader;
CREATE TEMPORARY TABLE tmp157_leader (
  org_id BIGINT NOT NULL PRIMARY KEY,
  leader_name VARCHAR(64) NOT NULL,
  leader_employee_id BIGINT NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp157_leader (org_id, leader_name, leader_employee_id) VALUES
  (2910000000000000001, '赵鹏飞', 7100000000000010001),
  (2910000000000000002, '孙浩然', 7100000000000010003),
  (2910000000000000003, '周明远', 7100000000000010005),
  (2910000000000000004, '郑思颖', 7100000000000010007),
  (2910000000000000005, '冯静怡', 7100000000000010009);

UPDATE ehr_org_node n
JOIN tmp157_leader l ON l.org_id = n.id
SET n.leader = l.leader_name,
    n.leader_employee_id = l.leader_employee_id,
    n.updated_at = NOW()
WHERE n.deleted = 0
  AND (IFNULL(n.leader, '') <> l.leader_name OR IFNULL(n.leader_employee_id, 0) <> l.leader_employee_id);

SELECT 'dept' label, COUNT(*) cnt FROM ehr_org_node WHERE id BETWEEN 2910000000000000000 AND 2910000000000000999 AND deleted=0;
SELECT 'with_leader' label, COUNT(*) cnt FROM ehr_org_node WHERE id BETWEEN 2910000000000000000 AND 2910000000000000999 AND deleted=0 AND leader IS NOT NULL AND leader<>'' AND leader_employee_id IS NOT NULL;
SELECT id, code, name, leader, leader_employee_id FROM ehr_org_node WHERE id BETWEEN 2910000000000000000 AND 2910000000000000999 AND deleted=0 ORDER BY id;
SELECT 'result' label, 'PROD-OK' cnt;
