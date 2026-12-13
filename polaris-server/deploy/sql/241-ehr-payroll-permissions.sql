-- 241 HR-财务发薪权限码与授权（2026-12-13）
-- 口径：发薪管理权限仅给 HR/财务相关角色 + 超管；员工自助「我的薪资」给 EMPLOYEE_SELF（全员）。
--   审批是全员基础权限，靠既有 EMPLOYEE_SELF 覆盖，本脚本不重复授权审批包、不收窄任何角色。
-- 菜单即时生效：sso_permission type=1 由 /api/auth/me 的 buildMenus 构建，无需重启 sso-account 播种。
-- 幂等：固定 ID + INSERT IGNORE；执行库 sso_ms。

USE sso_ms;

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 备份将被影响的角色授权（只备份目标权限码的既有授权行）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS bak_241_sso_role_permission LIKE sso_role_permission;
INSERT IGNORE INTO bak_241_sso_role_permission
SELECT rp.* FROM sso_role_permission rp
JOIN sso_permission p ON p.id = rp.permission_id AND p.deleted = 0
WHERE (p.app_code = 'ehr' AND p.code LIKE 'payroll%')
   OR (p.app_code = 'finance' AND p.code LIKE 'finance:payroll%');

-- ---------------------------------------------------------------------------
-- 1. EHR 应用：发薪管理菜单 + 我的薪资菜单 + 按钮权限
-- ---------------------------------------------------------------------------
-- 菜单：发薪管理（HR/财务）
INSERT IGNORE INTO sso_permission (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES (2026131300000001001, 'payroll', '发薪管理', 1, 0, 9, '薪资档案 + 薪资核算', NOW(), NOW(), 0, 'ehr');
-- 菜单：我的薪资（员工自助）
INSERT IGNORE INTO sso_permission (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES (2026131300000001002, 'payroll:self', '我的薪资', 1, 0, 10, '员工查看本人薪资明细', NOW(), NOW(), 0, 'ehr');

-- 按钮：挂在发薪管理菜单下
INSERT IGNORE INTO sso_permission (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES
 (2026131300000001011, 'payroll:create', '新建薪资核算单', 2, 2026131300000001001, 1, '', NOW(), NOW(), 0, 'ehr'),
 (2026131300000001012, 'payroll:edit', '编辑薪资核算单', 2, 2026131300000001001, 2, '', NOW(), NOW(), 0, 'ehr'),
 (2026131300000001013, 'payroll:submit', '提交审批', 2, 2026131300000001001, 3, '', NOW(), NOW(), 0, 'ehr'),
 (2026131300000001014, 'payroll:delete', '删除薪资核算单', 2, 2026131300000001001, 4, '', NOW(), NOW(), 0, 'ehr'),
 (2026131300000001015, 'payroll:withdraw', '撤回审批', 2, 2026131300000001001, 5, '', NOW(), NOW(), 0, 'ehr'),
 (2026131300000001016, 'payroll:approval-detail', '查看审批', 2, 2026131300000001001, 6, '', NOW(), NOW(), 0, 'ehr'),
 (2026131300000001017, 'payroll:archive:manage', '维护薪资档案', 2, 2026131300000001001, 7, '', NOW(), NOW(), 0, 'ehr');

-- ---------------------------------------------------------------------------
-- 2. 财务应用：发薪付款菜单
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_permission (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES (2026131300000002001, 'finance:payroll:payment', '发薪付款', 1, 0, 11, '按薪资单号查看付款单并标记已支付', NOW(), NOW(), 0, 'finance');
INSERT IGNORE INTO sso_permission (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES (2026131300000002011, 'finance:payroll:payment:mark', '标记已支付', 2, 2026131300000002001, 1, '', NOW(), NOW(), 0, 'finance');

-- ---------------------------------------------------------------------------
-- 3. 授权：发薪管理 → HR/财务相关角色 + 超管；我的薪资 → EMPLOYEE_SELF 全员
-- ---------------------------------------------------------------------------
-- 3.1 发薪管理菜单 + 全部按钮 → SUPER_ADMIN / EHR_ADMIN / EHR_STAFF / FINANCE_ADMIN / FINANCE_STAFF
INSERT IGNORE INTO sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_role r
JOIN sso_permission p ON p.app_code = 'ehr'
    AND p.code IN ('payroll','payroll:create','payroll:edit','payroll:submit','payroll:delete',
                   'payroll:withdraw','payroll:approval-detail','payroll:archive:manage')
    AND p.deleted = 0
WHERE r.code IN ('SUPER_ADMIN','EHR_ADMIN','EHR_STAFF','FINANCE_ADMIN','FINANCE_STAFF') AND r.deleted = 0;

-- 3.2 我的薪资 → EMPLOYEE_SELF（全员；不收窄、不改动其他权限）
INSERT IGNORE INTO sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_role r
JOIN sso_permission p ON p.app_code = 'ehr' AND p.code = 'payroll:self' AND p.deleted = 0
WHERE r.code = 'EMPLOYEE_SELF' AND r.deleted = 0;

-- 3.3 财务发薪付款 → SUPER_ADMIN / FINANCE_ADMIN / FINANCE_STAFF
INSERT IGNORE INTO sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_role r
JOIN sso_permission p ON p.app_code = 'finance'
    AND p.code IN ('finance:payroll:payment','finance:payroll:payment:mark') AND p.deleted = 0
WHERE r.code IN ('SUPER_ADMIN','FINANCE_ADMIN','FINANCE_STAFF') AND r.deleted = 0;

-- ---------------------------------------------------------------------------
-- 4. 校验
-- ---------------------------------------------------------------------------
SELECT p.app_code, p.code, p.type,
       (SELECT COUNT(*) FROM sso_role_permission rp WHERE rp.permission_id = p.id) AS role_cnt
FROM sso_permission p
WHERE p.app_code IN ('ehr','finance') AND p.code LIKE 'payroll%' AND p.deleted = 0
ORDER BY p.app_code, p.code;
SELECT '241 ehr payroll permissions done' AS result;
