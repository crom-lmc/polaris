-- 89-contract-role-split-sales-purchase.sql
-- 合同模块角色拆分：原 CONTRACT_STAFF（合同专员，13 码）同时授予销售中心 20 人 + 采购中心 10 人，
-- 现按业务方向收敛为两个角色，并软删除旧 CONTRACT_STAFF 角色。
--
-- 口径（用户确认）：
--   按业务方向收敛：采购角色只给采购计划/采购合同/付款计划 + 共用菜单；
--                   销售角色只给销售合同/收款计划 + 共用菜单。
--   旧角色 CONTRACT_STAFF 连角色一起删除（软删 deleted=1 + 清权限绑定 + 清账号授权）。
--
-- 权限分配（按权限码关联，不写死权限 ID，保证幂等与可移植）：
--   共用菜单(6)：contract:ledger:list 合同台账 / contract:payment:list 收付款计划 /
--               contract:material:list 物料分类 / contract:partner:list 供应商客户 /
--               contract:project:list 项目维护 / contract:item:edit 维护合同清单(按钮)
--   共用按钮(2)：contract:payment:edit 发起收付款计划 / contract:payment:attachment:upload 上传付款凭证
--   采购专属(3)：contract:plan:list 采购计划 / contract:ledger:purchase:list 采购合同 /
--               contract:payment:purchase:list 付款计划
--   销售专属(2)：contract:ledger:sales:list 销售合同 / contract:payment:sales:list 收款计划
--   ⇒ 采购 11 码，销售 10 码。
--
-- 组织归属：销售中心 XC00010009%（本级+下级 20 人）；采购中心 XC00010010%（本级+下级 10 人）。
-- 关联键：ehr_employee.account_id = sso_account.id（存量老账号 user_id 多为空），过滤离职 status<>60。
-- 幂等：全部 INSERT IGNORE / DELETE WHERE / UPDATE ... WHERE，可重复执行。
-- 注意：执行前备份 sso_ms.sso_role / sso_role_permission / sso_account_role 三张表。
-- 注意：含跨库多表 DELETE，执行时须带默认库（mysql sso_ms < 本文件），否则报 1046 No database selected。
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 新建两个方向角色
--    ID 段避开已用：2026112900000000901=CONTRACT_STAFF、0902=FINANCE_STAFF、0903=MEETING_STAFF
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_role (id, code, app_code, name, remark, created_at, updated_at, deleted) VALUES
(2026113000000000901, 'CONTRACT_PURCHASE_STAFF', 'contract', '采购合同专员',
 '采购中心：采购计划、采购合同、付款计划及共用主数据/清单维护', NOW(), NOW(), 0),
(2026113000000000902, 'CONTRACT_SALES_STAFF', 'contract', '销售合同专员',
 '销售中心：销售合同、收款计划及共用主数据/清单维护', NOW(), NOW(), 0);

-- ---------------------------------------------------------------------------
-- 2. 角色权限：按权限码关联
-- ---------------------------------------------------------------------------
-- 2a. 采购角色 = 共用(8) + 采购专属(3) = 11 码
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT 2026113000000000901, p.id
FROM sso_ms.sso_permission p
WHERE p.deleted = 0 AND p.app_code = 'contract'
  AND p.code IN (
    'contract:ledger:list', 'contract:payment:list',
    'contract:material:list', 'contract:partner:list', 'contract:project:list',
    'contract:item:edit', 'contract:payment:edit', 'contract:payment:attachment:upload',
    'contract:plan:list', 'contract:ledger:purchase:list', 'contract:payment:purchase:list'
  );

-- 2b. 销售角色 = 共用(8) + 销售专属(2) = 10 码
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT 2026113000000000902, p.id
FROM sso_ms.sso_permission p
WHERE p.deleted = 0 AND p.app_code = 'contract'
  AND p.code IN (
    'contract:ledger:list', 'contract:payment:list',
    'contract:material:list', 'contract:partner:list', 'contract:project:list',
    'contract:item:edit', 'contract:payment:edit', 'contract:payment:attachment:upload',
    'contract:ledger:sales:list', 'contract:payment:sales:list'
  );

-- ---------------------------------------------------------------------------
-- 3. 授权：按中心归属授予对应方向角色（30 人，过滤离职）
-- ---------------------------------------------------------------------------
-- 3a. 销售中心 → 销售合同专员
INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, 2026113000000000902
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010009%';

-- 3b. 采购中心 → 采购合同专员
INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, 2026113000000000901
FROM sso_ms.sso_account a
JOIN ehr.ehr_employee e ON e.account_id = a.id AND e.deleted = 0 AND e.status <> 60
WHERE a.deleted = 0 AND e.org_code LIKE 'XC00010010%';

-- ---------------------------------------------------------------------------
-- 4. 清理旧 CONTRACT_STAFF：移除账号授权 → 清权限绑定 → 软删角色
-- ---------------------------------------------------------------------------
DELETE ar FROM sso_ms.sso_account_role ar
JOIN sso_ms.sso_role r ON r.id = ar.role_id
WHERE r.code = 'CONTRACT_STAFF';

DELETE rp FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_role r ON r.id = rp.role_id
WHERE r.code = 'CONTRACT_STAFF';

UPDATE sso_ms.sso_role SET deleted = 1, updated_at = NOW()
WHERE code = 'CONTRACT_STAFF' AND deleted = 0;
