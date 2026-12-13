-- ============================================================================
-- 238 - 28 个空角色按部门归口配人（2026-12-13）
-- 依据：《45角色权限规划方案》第十节 角色—部门归口规则
-- 用户确认：整域空的 5 域按文档建议归口配齐三档；STAFF/USER 按历史整部门配，ADMIN 给部门负责人。
-- 关联键：ehr_employee.account_id = sso_account.id（存量老账号 user_id 多为空，不可用），过滤离职 status<>60。
-- 范围校验（在职有账号）：财务25 人力27 运营21 销售+采购30 总裁办4 服务台12 基础设施项目18 研发体系239。
-- 幂等：sso_account_role 主键(account_id,role_id) + INSERT IGNORE，可重复执行；全程按 role.code 关联，不写死数字 ID。
-- 纯新增：不删除任何现有授权，不动 EMPLOYEE_SELF/审批包。
-- 备份：bak_238_account_role_before；回滚见文末。
-- ============================================================================

USE sso_ms;

-- 0. 备份（执行前全量快照）
DROP TABLE IF EXISTS bak_238_account_role_before;
CREATE TABLE bak_238_account_role_before LIKE sso_account_role;
INSERT INTO bak_238_account_role_before SELECT * FROM sso_account_role;

-- ===========================================================================
-- A 类：已有业务域的剩余档位（13 个）
--   A1-A9  USER 只读档 → 归口部门全员（STAFF 已存在，USER 为只读子集，权限并集无副作用）
--   A10-A13 ADMIN 档 → 归口部门负责人（缺 ADMIN 的域）
-- ===========================================================================

-- A1 合同 CONTRACT_USER → 销售中心 + 采购中心全员
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'CONTRACT_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND (e.org_code LIKE 'XC00010009%' OR e.org_code LIKE 'XC00010010%');

-- A2 财务 FINANCE_USER → 财务中心
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'FINANCE_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010003%';

-- A3 人事 EHR_USER → 人力资源中心
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'EHR_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010004%';

-- A4 内容 CMS_USER → 运营中心
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'CMS_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010008%';

-- A5 社区 FORUM_USER → 运营中心
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'FORUM_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010008%';

-- A6 会议 MEETING_USER → 总裁办
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'MEETING_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010011%';

-- A7 调度 JOB_USER → 广州·基础设施项目
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'JOB_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC0001000700010002%';

-- A8 接口 OPENAPI_USER → 研发体系（4 个研发部全部项目）
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'OPENAPI_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND (e.org_code LIKE 'XC000100010001%' OR e.org_code LIKE 'XC000100020001%' OR e.org_code LIKE 'XC000100060002%' OR e.org_code LIKE 'XC000100070001%');

-- A9 服务台 SERVICE_USER → 各子公司服务台
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code = 'SERVICE_USER' AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code IN ('XC000100010009','XC000100020009','XC000100040009','XC000100060009','XC000100070009');

-- A10-A13 ADMIN 档（映射表：负责人账号 → 角色码）
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT m.aid, r.id FROM (
  SELECT 2640000000000000031 AS aid, 'FORUM_ADMIN' AS code   -- 丁军涛 运营中心负责人
  UNION ALL SELECT 2500000000000000001, 'MEETING_ADMIN'      -- 吴刚娜 总裁办负责人
  UNION ALL SELECT 2500000000000000055, 'JOB_ADMIN'          -- 周艳丽 广州研发部负责人（基础设施项目归口）
  UNION ALL SELECT 2500000000000000009, 'OPENAPI_ADMIN'      -- 谢强强 西安研发部负责人
  UNION ALL SELECT 2500000000000000027, 'OPENAPI_ADMIN'      -- 许华   北京研发部负责人
  UNION ALL SELECT 2500000000000000044, 'OPENAPI_ADMIN'      -- 吴强艳 上海研发部负责人
  UNION ALL SELECT 2500000000000000055, 'OPENAPI_ADMIN'      -- 周艳丽 广州研发部负责人
) m
JOIN sso_role r ON r.code = m.code AND r.deleted = 0
JOIN sso_account a ON a.id = m.aid AND a.deleted = 0;

-- ===========================================================================
-- B 类：整域空的 5 域（15 个）— 按文档建议归口，一次性配齐 ADMIN/STAFF/USER
--   ASSET → 财务中心； AUDIT → 总裁办； FILE/SETTINGS → 研发体系； WIKI → 运营中心
-- ===========================================================================

-- B1 ASSET_* → 财务中心（ADMIN 曾洋伟；STAFF/USER 财务中心全员）
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code IN ('ASSET_STAFF','ASSET_USER') AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010003%';
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT 2500000000000000031, r.id FROM sso_role r WHERE r.code = 'ASSET_ADMIN' AND r.deleted = 0;

-- B2 AUDIT_* → 总裁办（ADMIN 吴刚娜；STAFF/USER 总裁办全员）
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code IN ('AUDIT_STAFF','AUDIT_USER') AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010011%';
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT 2500000000000000001, r.id FROM sso_role r WHERE r.code = 'AUDIT_ADMIN' AND r.deleted = 0;

-- B3 FILE_* → 研发体系（ADMIN 4 研发部负责人；STAFF/USER 研发体系全员）
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code IN ('FILE_STAFF','FILE_USER') AND r.deleted = 0
WHERE a.deleted = 0 AND (e.org_code LIKE 'XC000100010001%' OR e.org_code LIKE 'XC000100020001%' OR e.org_code LIKE 'XC000100060002%' OR e.org_code LIKE 'XC000100070001%');
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT m.aid, r.id FROM (
  SELECT 2500000000000000009 AS aid UNION ALL SELECT 2500000000000000027
  UNION ALL SELECT 2500000000000000044 UNION ALL SELECT 2500000000000000055
) m JOIN sso_role r ON r.code = 'FILE_ADMIN' AND r.deleted = 0;

-- B4 SETTINGS_* → 研发体系（ADMIN 4 研发部负责人；STAFF/USER 研发体系全员）
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code IN ('SETTINGS_STAFF','SETTINGS_USER') AND r.deleted = 0
WHERE a.deleted = 0 AND (e.org_code LIKE 'XC000100010001%' OR e.org_code LIKE 'XC000100020001%' OR e.org_code LIKE 'XC000100060002%' OR e.org_code LIKE 'XC000100070001%');
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT m.aid, r.id FROM (
  SELECT 2500000000000000009 AS aid UNION ALL SELECT 2500000000000000027
  UNION ALL SELECT 2500000000000000044 UNION ALL SELECT 2500000000000000055
) m JOIN sso_role r ON r.code = 'SETTINGS_ADMIN' AND r.deleted = 0;

-- B5 WIKI_* → 运营中心（ADMIN 丁军涛；STAFF/USER 运营中心全员）
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT a.id, r.id FROM sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
JOIN sso_role r ON r.code IN ('WIKI_STAFF','WIKI_USER') AND r.deleted = 0
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010008%';
INSERT IGNORE INTO sso_account_role (account_id, role_id)
SELECT 2640000000000000031, r.id FROM sso_role r WHERE r.code = 'WIKI_ADMIN' AND r.deleted = 0;

-- ===========================================================================
-- 校验：28 个角色账号数应全部 > 0
-- ===========================================================================
SELECT r.code, r.name,
       (SELECT COUNT(*) FROM sso_account_role ar WHERE ar.role_id = r.id) AS accts
FROM sso_role r
WHERE r.deleted = 0
  AND (SELECT COUNT(*) FROM sso_account_role ar WHERE ar.role_id = r.id) = 0
ORDER BY r.code;
-- 期望：0 行（无空角色残留）

-- ===========================================================================
-- 回滚（如需）：
--   DELETE ar FROM sso_account_role ar
--   WHERE NOT EXISTS (SELECT 1 FROM bak_238_account_role_before b
--                     WHERE b.account_id=ar.account_id AND b.role_id=ar.role_id);
--   即删除所有本次新增、保留备份表中原有授权。
-- ============================================================================
