-- 315-cms-demo-booking-permission.sql
-- CMS 演示预约：独立菜单与按钮权限 + 角色授权（2026-12-23）
--
-- 背景：314 创建了 cms_demo_booking 表与公开提交/管理端接口，
--       管理端最初临时复用 link:view / link:manage（友情链接权限），
--       本脚本注册独立权限点，并撤销临时复用，避免与友链权限耦合。
--
-- 权限树：
--   demo:booking:view    演示预约（菜单，CMS 顶级，sort=7）
--   demo:booking:manage  跟进预约（按钮，挂在演示预约菜单下）
-- 服务端 @Permit：
--   GET  /api/cms/demo-bookings/page          -> PermissionCodes.DEMO_BOOKING_VIEW
--   PATCH /api/cms/demo-bookings/{id}/status  -> PermissionCodes.DEMO_BOOKING_MANAGE
-- 授权口径（与友链权限一致）：
--   菜单：SUPER_ADMIN / CMS_ADMIN / CMS_STAFF / CMS_USER
--   按钮：SUPER_ADMIN / CMS_ADMIN（仅内容管理员可改跟进状态）
-- 幂等：权限点按 code 判重 + 固定 ID；角色授权 INSERT IGNORE。
-- 生效：account 服务重启刷新权限快照后，新令牌下发；已登录用户重新登录或等令牌刷新。

-- ============================ 0. 备份权限树 ============================
CREATE TABLE IF NOT EXISTS sso_ms.bak_315_sso_permission LIKE sso_ms.sso_permission;
INSERT IGNORE INTO sso_ms.bak_315_sso_permission
  SELECT * FROM sso_ms.sso_permission
  WHERE code IN ('demo:booking:view', 'demo:booking:manage');

-- ============================ 1. 菜单 ============================
INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612230000000001, 'demo:booking:view', '演示预约', 1, 0, 7,
       '推广平台演示预约线索查看', NOW(), NOW(), 0, 'cms'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM sso_ms.sso_permission WHERE code = 'demo:booking:view' AND app_code = 'cms'
);

-- ============================ 2. 按钮 ============================
INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612230000000002, 'demo:booking:manage', '跟进预约', 2, p.id, 0,
       '修改演示预约跟进状态', NOW(), NOW(), 0, 'cms'
FROM sso_ms.sso_permission p
WHERE p.code = 'demo:booking:view' AND p.app_code = 'cms' AND p.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM sso_ms.sso_permission x WHERE x.code = 'demo:booking:manage' AND x.app_code = 'cms'
  );

-- ============================ 3. 角色授权 ============================
-- 菜单：查看权限
INSERT IGNORE INTO sso_ms.sso_role_permission (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM sso_ms.sso_role r
  JOIN sso_ms.sso_permission p
    ON p.code = 'demo:booking:view' AND p.app_code = 'cms' AND p.deleted = 0
 WHERE r.deleted = 0
   AND r.code IN ('SUPER_ADMIN', 'CMS_ADMIN', 'CMS_STAFF', 'CMS_USER');

-- 按钮：跟进状态修改权限
INSERT IGNORE INTO sso_ms.sso_role_permission (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM sso_ms.sso_role r
  JOIN sso_ms.sso_permission p
    ON p.code = 'demo:booking:manage' AND p.app_code = 'cms' AND p.deleted = 0
 WHERE r.deleted = 0
   AND r.code IN ('SUPER_ADMIN', 'CMS_ADMIN');

-- ============================ 4. 校验 ============================
SELECT id, code, name, type, parent_id, sort, app_code
  FROM sso_ms.sso_permission
 WHERE code IN ('demo:booking:view', 'demo:booking:manage')
 ORDER BY id;

SELECT r.code AS role_code, p.code AS permission_code
  FROM sso_ms.sso_role_permission rp
  JOIN sso_ms.sso_role r ON r.id = rp.role_id AND r.deleted = 0
  JOIN sso_ms.sso_permission p ON p.id = rp.permission_id AND p.deleted = 0
 WHERE p.code IN ('demo:booking:view', 'demo:booking:manage')
 ORDER BY r.code, p.code;

SELECT '315 cms demo booking permission done' AS result;
