-- 235 收敛资产审批按钮授权：撤销 231 的全角色授权，回归 230 的相关角色口径（2026-12-13）
-- 背景：231 为让 45 个角色在授权抽屉里都能勾选，把 5 个审批按钮 CROSS JOIN 授权给了全部角色；
--       用户要求收敛，只保留资产业务相关角色。
-- 口径：仅 SUPER_ADMIN / ASSET_ADMIN / ASSET_STAFF / EMPLOYEE_SELF 保留（与 230 及三模块其他按钮一致）。
-- 幂等：DELETE 非相关角色授权 + INSERT IGNORE 补相关角色授权；执行前后均可重复执行。
-- 安全：前端仍按「权限 + 审批中 + 发起人」控制入口显隐，服务端按实例状态/发起人二次校验。

USE sso_ms;

-- ---------- 1. 备份撤销前授权 ----------
CREATE TABLE IF NOT EXISTS sso_ms.bak_20261213_roleperm_before_235 LIKE sso_ms.sso_role_permission;
INSERT INTO sso_ms.bak_20261213_roleperm_before_235
SELECT * FROM sso_ms.sso_role_permission
WHERE NOT EXISTS (SELECT 1 FROM sso_ms.bak_20261213_roleperm_before_235);

-- ---------- 2. 撤销 5 个审批按钮在非相关角色上的授权 ----------
DELETE rp FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id AND p.deleted = 0
JOIN sso_ms.sso_role r ON r.id = rp.role_id
WHERE p.code IN (
    'asset:dispose:list:approval-detail',
    'asset:check:list:approval-detail',
    'asset:check:withdraw',
    'asset:depreciation:list:approval-detail',
    'asset:depreciation:withdraw')
  AND r.code NOT IN ('SUPER_ADMIN', 'ASSET_ADMIN', 'ASSET_STAFF', 'EMPLOYEE_SELF');

-- ---------- 3. 确保 4 个相关角色都有授权（幂等补齐） ----------
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_ms.sso_role r
CROSS JOIN sso_ms.sso_permission p
WHERE r.deleted = 0
  AND p.deleted = 0
  AND r.code IN ('SUPER_ADMIN', 'ASSET_ADMIN', 'ASSET_STAFF', 'EMPLOYEE_SELF')
  AND p.code IN (
    'asset:dispose:list:approval-detail',
    'asset:check:list:approval-detail',
    'asset:check:withdraw',
    'asset:depreciation:list:approval-detail',
    'asset:depreciation:withdraw');

-- ---------- 4. 校验 ----------
SELECT p.code, COUNT(rp.role_id) granted_roles,
       GROUP_CONCAT(r.code ORDER BY r.code) role_list
FROM sso_ms.sso_permission p
LEFT JOIN sso_ms.sso_role_permission rp ON rp.permission_id = p.id
LEFT JOIN sso_ms.sso_role r ON r.id = rp.role_id AND r.deleted = 0
WHERE p.deleted = 0 AND p.code IN (
  'asset:dispose:list:approval-detail',
  'asset:check:list:approval-detail',
  'asset:check:withdraw',
  'asset:depreciation:list:approval-detail',
  'asset:depreciation:withdraw')
GROUP BY p.code ORDER BY p.code;

SELECT '235 asset approval buttons revoked to related roles done' AS result;
