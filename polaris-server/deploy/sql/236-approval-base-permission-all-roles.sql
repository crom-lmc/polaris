-- 236 审批基础权限全员化（2026-12-13）
-- 依据：用户对 45 角色规划方案的确认——审批是全员基础权限，系统有加签机制，任何人都可能被卷入审批。
-- 口径：
--   1) 审批中心基础权限包授予全部 45 个启用角色（菜单 + 待办提醒 + 审批操作按钮 + 审批 Tab + 待办卡片）；
--   2) 5 个资产审批按钮恢复全员授权（撤销 235 的 4 角色收敛）；
--   3) EMPLOYEE_SELF 现有审批管理动作保留，不收窄；42 业务角色业务权限、超管全量均不动；
--   4) 真正审批权由 settings 审批引擎按实例审批人身份二次校验，权限码只控入口显隐，不会越权。
-- 幂等：备份表 + INSERT IGNORE（PRIMARY(role_id,permission_id)）。

USE sso_ms;

-- ---------- 1. 备份当前授权 ----------
CREATE TABLE IF NOT EXISTS bak_20261213_roleperm_before_236 LIKE sso_role_permission;
INSERT INTO bak_20261213_roleperm_before_236
SELECT * FROM sso_role_permission
WHERE NOT EXISTS (SELECT 1 FROM bak_20261213_roleperm_before_236);

-- ---------- 2. 审批基础权限包 → 全部启用角色 ----------
INSERT IGNORE INTO sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_role r
CROSS JOIN sso_permission p
WHERE r.deleted = 0
  AND p.deleted = 0
  AND p.code IN (
    -- 审批中心菜单 / 待办提醒
    'approval:center', 'messages',
    -- 审批操作按钮
    'approval:approval', 'approval:query', 'approval:view', 'approval:refresh',
    'approval:batch-approve', 'approval:batch-reject', 'approval:urge', 'approval:export',
    -- 待办/消息操作
    'messages:search', 'messages:mark-all-read', 'messages:reset',
    -- 审批 Tab（待我审批/已审批/我发起的/抄送我/我委托的/运营）
    'approval:todo:todo-approval', 'approval:done', 'approval:started',
    'approval:cc', 'approval:delegated', 'approval:ops',
    -- 消息 Tab
    'messages:todo', 'messages:message',
    -- 概览卡片（待审批/待办/未读消息）
    'dashboard:pending-approval', 'dashboard:todo', 'dashboard:unread-msg');

-- ---------- 3. 5 个资产审批按钮恢复全员 ----------
INSERT IGNORE INTO sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_role r
CROSS JOIN sso_permission p
WHERE r.deleted = 0
  AND p.deleted = 0
  AND p.code IN (
    'asset:dispose:list:approval-detail',
    'asset:check:list:approval-detail', 'asset:check:withdraw',
    'asset:depreciation:list:approval-detail', 'asset:depreciation:withdraw');

-- ---------- 4. 校验 ----------
SELECT COUNT(*) AS total_enabled_roles FROM sso_role WHERE deleted = 0;

SELECT p.code, COUNT(rp.role_id) AS granted_roles
FROM sso_permission p
LEFT JOIN sso_role_permission rp ON rp.permission_id = p.id
JOIN sso_role r ON r.id = rp.role_id AND r.deleted = 0
WHERE p.deleted = 0 AND p.code IN (
  'approval:center','messages','approval:approval','approval:query','approval:view','approval:refresh',
  'approval:batch-approve','approval:batch-reject','approval:urge','approval:export',
  'messages:search','messages:mark-all-read','messages:reset',
  'approval:todo:todo-approval','approval:done','approval:started','approval:cc','approval:delegated','approval:ops',
  'messages:todo','messages:message','dashboard:pending-approval','dashboard:todo','dashboard:unread-msg',
  'asset:dispose:list:approval-detail','asset:check:list:approval-detail','asset:check:withdraw',
  'asset:depreciation:list:approval-detail','asset:depreciation:withdraw')
GROUP BY p.code ORDER BY granted_roles, p.code;

SELECT '236 approval base permission to all roles done' AS result;
