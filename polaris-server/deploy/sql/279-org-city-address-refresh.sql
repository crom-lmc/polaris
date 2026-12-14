-- 279-org-city-address-refresh.sql
-- 按组织继承规则刷新 ehr_org_node.city 与 address（办公地点）
-- 规则：星辰科技(广州/上海/北京)有限公司及其所有下级部门 -> 对应城市；其余组织(含集团/总裁办/职能中心) -> 西安
--       办公地点 = 城市 + 研发中心
-- 幂等：按 id 精确 UPDATE，可重复执行

START TRANSACTION;

-- 0) 备份当前节点字段
DROP TABLE IF EXISTS ehr.org_node_bak_20261214_cityaddr;
CREATE TABLE ehr.org_node_bak_20261214_cityaddr AS SELECT id, code, name, city, address FROM ehr.ehr_org_node WHERE deleted = 0;

-- 1) 逐节点刷新 city + address
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2116787731965128706 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2116787732028043266 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '北京', address = '北京研发中心' WHERE id = 2116787732984344578 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2116787733236002819 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2117594242719113217 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '上海', address = '上海研发中心' WHERE id = 2117997570036772865 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '广州', address = '广州研发中心' WHERE id = 2117997702895546370 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118304758223499265 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2900000000000000001 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2900000000000000011 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2910000000000000006 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2116787732158066689 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2116787732598468609 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2116787732858515457 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '北京', address = '北京研发中心' WHERE id = 2116787733110173698 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '广州', address = '广州研发中心' WHERE id = 2117998318636150785 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '上海', address = '上海研发中心' WHERE id = 2117998407475703810 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118304758340939777 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118304758600986625 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118304758731010050 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118304758986862593 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305688570458113 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305688633372673 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305688700481538 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305688763396098 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305689082163201 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305689333821442 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305689459650562 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2118305689656782850 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2900000000000000002 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2900000000000000003 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2900000000000000004 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2900000000000000012 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2900000000000000013 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2910000000000000001 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '上海', address = '上海研发中心' WHERE id = 2910000000000000002 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '北京', address = '北京研发中心' WHERE id = 2910000000000000003 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '广州', address = '广州研发中心' WHERE id = 2910000000000000004 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2910000000000000005 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2400000000000000001 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2400000000000000002 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '西安', address = '西安研发中心' WHERE id = 2400000000000000003 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '北京', address = '北京研发中心' WHERE id = 2400000000000000004 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '北京', address = '北京研发中心' WHERE id = 2400000000000000005 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '北京', address = '北京研发中心' WHERE id = 2400000000000000006 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '上海', address = '上海研发中心' WHERE id = 2400000000000000007 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '上海', address = '上海研发中心' WHERE id = 2400000000000000008 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '广州', address = '广州研发中心' WHERE id = 2400000000000000009 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '广州', address = '广州研发中心' WHERE id = 2400000000000000010 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '广州', address = '广州研发中心' WHERE id = 2400000000000000011 AND deleted = 0;
UPDATE ehr.ehr_org_node SET city = '广州', address = '广州研发中心' WHERE id = 2400000000000000012 AND deleted = 0;

COMMIT;

-- 2) 验证：城市分布 / 办公地点分布 / 剩余空值
SELECT city, COUNT(*) cnt FROM ehr.ehr_org_node WHERE deleted = 0 GROUP BY city ORDER BY city;
SELECT address, COUNT(*) cnt FROM ehr.ehr_org_node WHERE deleted = 0 GROUP BY address ORDER BY address;
SELECT COUNT(*) empty_city FROM ehr.ehr_org_node WHERE deleted = 0 AND (city IS NULL OR city = '');
SELECT COUNT(*) empty_addr FROM ehr.ehr_org_node WHERE deleted = 0 AND (address IS NULL OR address = '');
