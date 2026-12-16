-- ============================================================================
-- 301 - 资产调拨「撤回」按钮权限与角色授权（2026-12-17）
--
-- 背景：调拨单在待接收（WAITING）状态下，调拨人（原保管人）可以撤回；
--       撤回后单据置 CANCELLED，资产恢复到调拨前状态。
--       PC/App 列表仅在「待接收 + 调拨人本人」时展示撤回入口。
--
-- 权限码：asset:transfer:withdraw（挂 asset:transfer:list 菜单下，按钮级）
--   - 服务端 @Permit 用 PermissionCodes.ASSET_TRANSFER_WITHDRAW 校验；
--   - 启动 BootstrapInitializer.ASSET_BUILTIN 会幂等补种权限点，本脚本再显式 INSERT IGNORE 兜底。
--
-- 授权角色：SUPER_ADMIN / ASSET_ADMIN / ASSET_STAFF / ASSET_USER / EMPLOYEE_SELF
--   - 员工自助（EMPLOYEE_SELF）在 App 上发起调拨后也需要能撤回，与 297 调拨权限口径一致。
--
-- 幂等：权限点固定 ID + INSERT IGNORE；角色授权 INSERT IGNORE。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 301-asset-transfer-withdraw-permission.sql
-- ============================================================================

USE `sso_ms`;

-- ---------- 1. 权限点（父级为 asset:transfer:list） ----------
-- 父菜单 ID 用 141 的雪花 ID；若环境用 BootstrapInitializer 自动补种，parent_id 也能对上。
INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT
  202612170000000131, 'asset:transfer:withdraw', '撤回调拨单', 2, p.id, 2,
  '', NOW(), NOW(), 0, 'asset'
FROM `sso_ms`.`sso_permission` p
WHERE p.`code` = 'asset:transfer:list' AND p.`app_code` = 'asset' AND p.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sso_ms`.`sso_permission` x WHERE x.`code` = 'asset:transfer:withdraw' AND x.`app_code` = 'asset');

-- ---------- 2. 角色授权 ----------
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM `sso_ms`.`sso_role` r
  JOIN `sso_ms`.`sso_permission` p
    ON p.`code` = 'asset:transfer:withdraw' AND p.`app_code` = 'asset' AND p.`deleted` = 0
 WHERE r.`code` IN ('SUPER_ADMIN','ASSET_ADMIN','ASSET_STAFF','ASSET_USER','EMPLOYEE_SELF')
   AND r.`deleted` = 0;

-- ---------- 3. 校验 ----------
SELECT id, code, name, parent_id, sort FROM `sso_ms`.`sso_permission`
WHERE code = 'asset:transfer:withdraw' AND app_code = 'asset';

SELECT r.code, COUNT(*) AS cnt
FROM `sso_ms`.`sso_role_permission` rp
JOIN `sso_ms`.`sso_role` r ON r.id = rp.role_id AND r.deleted = 0
JOIN `sso_ms`.`sso_permission` p ON p.id = rp.permission_id AND p.deleted = 0
WHERE p.code = 'asset:transfer:withdraw'
GROUP BY r.code ORDER BY r.code;

SELECT '301 asset transfer withdraw permission done' AS result;
