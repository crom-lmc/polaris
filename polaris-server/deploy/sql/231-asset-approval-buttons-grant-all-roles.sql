-- 231 资产审批按钮授权到全部角色（2026-12-13）
-- 背景：角色列表已去掉 visibleRoleIds 按账号持有过滤，页面可见全部 45 个角色；
--       230 新增的 5 个审批按钮此前只授权 SUPER_ADMIN/ASSET_ADMIN/ASSET_STAFF/EMPLOYEE_SELF 4 个角色。
-- 口径：5 个按钮授权给全部启用的角色（含 0 账号空壳角色）及其全部可见角色，
--       使每个角色在「授权」抽屉里都能看到并勾选。
-- 安全：前端仍按「权限 + 审批中 + 发起人」控制入口显隐，服务端按实例状态/发起人二次校验，
--       全量授权不会让非发起人看到撤回入口，也不会越权操作他人审批。
-- 幂等：sso_role_permission PRIMARY(role_id, permission_id) + INSERT IGNORE。

-- ---------- 1. 备份授权表（仅在备份为空时写一次） ----------
CREATE TABLE IF NOT EXISTS sso_ms.bak_20261213_roleperm_before_231 LIKE sso_ms.sso_role_permission;
INSERT INTO sso_ms.bak_20261213_roleperm_before_231
SELECT * FROM sso_ms.sso_role_permission
WHERE NOT EXISTS (SELECT 1 FROM sso_ms.bak_20261213_roleperm_before_231);

-- ---------- 2. 全量授权 ----------
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_ms.sso_role r
CROSS JOIN sso_ms.sso_permission p
WHERE r.deleted = 0
  AND p.deleted = 0
  AND p.code IN (
    'asset:dispose:list:approval-detail',
    'asset:check:list:approval-detail',
    'asset:check:withdraw',
    'asset:depreciation:list:approval-detail',
    'asset:depreciation:withdraw');

-- ---------- 3. 校验 ----------
SELECT p.code, COUNT(rp.role_id) granted_roles
FROM sso_ms.sso_permission p
LEFT JOIN sso_ms.sso_role_permission rp ON rp.permission_id = p.id
JOIN sso_ms.sso_role r ON r.id = rp.role_id AND r.deleted = 0
WHERE p.deleted = 0 AND p.code IN (
  'asset:dispose:list:approval-detail',
  'asset:check:list:approval-detail',
  'asset:check:withdraw',
  'asset:depreciation:list:approval-detail',
  'asset:depreciation:withdraw')
GROUP BY p.code ORDER BY p.code;

SELECT '231 asset approval buttons granted to all roles done' AS result;
