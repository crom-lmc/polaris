-- 237 回滚 236 审批基础权限全员化（2026-12-13）
-- 依据：用户确认——EMPLOYEE_SELF 本身已包含全部审批权限，且 404 个真实账号 100% 持有它，
--       审批"全员覆盖"天然成立，无需把审批包授权给全部 45 个角色（多为无账号空壳角色）。
-- 校验：236 执行前 EMPLOYEE_SELF 已覆盖 29/29 个审批权限码，无任何缺失。
-- 做法：把 236 涉及的 29 个权限码的授权，精确恢复到备份表 bak_20261213_roleperm_before_236 的状态
--       （删除 236 新增的授权，保留原有授权，不误伤其他权限）。
-- 幂等：DELETE ... WHERE NOT EXISTS（再次执行无副作用）。

USE sso_ms;

-- ---------- 1. 备份当前（回滚前）授权 ----------
CREATE TABLE IF NOT EXISTS bak_20261213_roleperm_before_237 LIKE sso_role_permission;
INSERT INTO bak_20261213_roleperm_before_237
SELECT * FROM sso_role_permission
WHERE NOT EXISTS (SELECT 1 FROM bak_20261213_roleperm_before_237);

-- ---------- 2. 删除 236 新增的授权（当前有、但 236 前备份里没有的） ----------
DELETE rp FROM sso_role_permission rp
JOIN sso_permission p ON p.id = rp.permission_id
WHERE p.code IN (
  'approval:center','messages','approval:approval','approval:query','approval:view','approval:refresh',
  'approval:batch-approve','approval:batch-reject','approval:urge','approval:export',
  'messages:search','messages:mark-all-read','messages:reset',
  'approval:todo:todo-approval','approval:done','approval:started','approval:cc','approval:delegated','approval:ops',
  'messages:todo','messages:message','dashboard:pending-approval','dashboard:todo','dashboard:unread-msg',
  'asset:dispose:list:approval-detail','asset:check:list:approval-detail','asset:check:withdraw',
  'asset:depreciation:list:approval-detail','asset:depreciation:withdraw')
  AND NOT EXISTS (
    SELECT 1 FROM bak_20261213_roleperm_before_236 b
    WHERE b.role_id = rp.role_id AND b.permission_id = rp.permission_id);

-- ---------- 3. 补回 236 前存在、但可能被误删的授权（精确对齐备份） ----------
INSERT IGNORE INTO sso_role_permission (role_id, permission_id)
SELECT b.role_id, b.permission_id
FROM bak_20261213_roleperm_before_236 b
JOIN sso_permission p ON p.id = b.permission_id
WHERE p.code IN (
  'approval:center','messages','approval:approval','approval:query','approval:view','approval:refresh',
  'approval:batch-approve','approval:batch-reject','approval:urge','approval:export',
  'messages:search','messages:mark-all-read','messages:reset',
  'approval:todo:todo-approval','approval:done','approval:started','approval:cc','approval:delegated','approval:ops',
  'messages:todo','messages:message','dashboard:pending-approval','dashboard:todo','dashboard:unread-msg',
  'asset:dispose:list:approval-detail','asset:check:list:approval-detail','asset:check:withdraw',
  'asset:depreciation:list:approval-detail','asset:depreciation:withdraw')
  AND NOT EXISTS (
    SELECT 1 FROM sso_role_permission rp
    WHERE rp.role_id = b.role_id AND rp.permission_id = b.permission_id);

-- ---------- 4. 校验：与 236 前备份逐码比对授权角色数 ----------
SELECT p.code,
  (SELECT COUNT(*) FROM sso_role_permission rp WHERE rp.permission_id=p.id) AS after_roles,
  (SELECT COUNT(*) FROM bak_20261213_roleperm_before_236 b WHERE b.permission_id=p.id) AS before_roles
FROM sso_permission p
WHERE p.deleted=0 AND p.code IN (
  'approval:center','messages','approval:approval','approval:query','approval:view','approval:refresh',
  'approval:batch-approve','approval:batch-reject','approval:urge','approval:export',
  'messages:search','messages:mark-all-read','messages:reset',
  'approval:todo:todo-approval','approval:done','approval:started','approval:cc','approval:delegated','approval:ops',
  'messages:todo','messages:message','dashboard:pending-approval','dashboard:todo','dashboard:unread-msg',
  'asset:dispose:list:approval-detail','asset:check:list:approval-detail','asset:check:withdraw',
  'asset:depreciation:list:approval-detail','asset:depreciation:withdraw')
ORDER BY p.code;

SELECT '237 rollback 236 done' AS result;
