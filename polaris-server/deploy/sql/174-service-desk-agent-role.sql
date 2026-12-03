-- 174 服务台账号补齐：新增「服务台专员」角色（仅接单处理范围）+ 追加员工自助角色 + 邮箱 + 应用授权
-- 幂等：角色/角色权限/账号角色/应用授权均 INSERT IGNORE；邮箱仅补空值。
-- 目标账号：冯静怡、陈志强、褚晓峰、卫安然（sso_ms.sso_account.username）

SET @role_id = (SELECT id FROM sso_ms.sso_role WHERE code = 'SERVICE_AGENT' LIMIT 1);
SET @role_id = IF(@role_id IS NULL, 2026120300000000617, @role_id);

INSERT IGNORE INTO sso_ms.sso_role (id, code, app_code, name, remark, created_at, updated_at, deleted)
SELECT @role_id, 'SERVICE_AGENT', 'service', '服务台专员',
       '接单处理范围：工单池、接单处理视图、工单详情、认领、处理完成、统一待办',
       NOW(), NOW(), 0
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_role WHERE code = 'SERVICE_AGENT');

-- 权限范围严格限制为「接服务单」，不含目录/规则/FAQ/统计导出等管理权限
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT @role_id, p.id
FROM sso_ms.sso_permission p
WHERE p.code IN (
  'service:pool:list',
  'service:handle:list',
  'service:detail:list',
  'service:ticket:claim',
  'service:ticket:resolve',
  'service:todo:list'
);

-- 邮箱按平台既有规则 username@xckj.com 补齐（已有邮箱不覆盖）
UPDATE sso_ms.sso_account
SET email = CONCAT(username, '@xckj.com'), updated_at = NOW()
WHERE username IN ('fengjingyi', 'chenzhiqiang', 'chuxiaofeng', 'weianran')
  AND (email IS NULL OR email = '');

-- 两个角色：服务台专员（接单）+ 员工自助
INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, r.id
FROM sso_ms.sso_account a
CROSS JOIN sso_ms.sso_role r
WHERE a.username IN ('fengjingyi', 'chenzhiqiang', 'chuxiaofeng', 'weianran')
  AND r.code IN ('SERVICE_AGENT', 'EMPLOYEE_SELF');

-- SQL 直接造数不触发代码层「权限码反推应用授权」，此处按员工自助口径补齐应用授权
INSERT IGNORE INTO sso_ms.sso_account_app (account_id, app_id)
SELECT a.id, app.id
FROM sso_ms.sso_account a
CROSS JOIN sso_ms.sso_application app
WHERE a.username IN ('fengjingyi', 'chenzhiqiang', 'chuxiaofeng', 'weianran')
  AND app.code IN ('sso-center', 'ehr', 'forum', 'meeting', 'portal', 'service', 'wiki', 'finance');
