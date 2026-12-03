-- 修复 service / wiki 应用访问：按权限码反推应用授权（复用 SQL24 既定机制）
--
-- 根因：账号「我的应用」磁贴与 SSO 换票只认 sso_account_app（应用授权），
--       角色里勾选的 service:*/wiki:* 只是权限码，是两套独立机制。
--       用户既定口径（SQL24）：账号通过角色拥有某应用任意有效权限码 => 自动获得该应用授权，
--       不逐个账号手工赋权。
--       SQL24 执行于 2026-11-26，而 service(2026120200000000504)、wiki(2026120100000000503)
--       应用注册更晚，从未跑过反推，导致 349 个拥有权限码的账号无应用授权，
--       「我的应用」不显示卡片、OAuth 换票 403。
--
-- 处理：
--   1) 按权限码反推补 service/wiki 的 sso_account_app 授权（幂等 INSERT IGNORE）。
--   2) 新开户默认应用埋点加入 service/wiki（默认角色 EMPLOYEE_SELF 已含两应用权限码，
--      故增量也应按口径自动开通，避免新账号再次漏授权）。
-- 幂等：全部 INSERT IGNORE + UPDATE 固定值，可重复执行；执行前备份涉及表。
-- 执行库：sso_ms / settings；106 MySQL 5.7。

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `sso_ms`.`bak_172_account_app` LIKE `sso_ms`.`sso_account_app`;
INSERT IGNORE INTO `sso_ms`.`bak_172_account_app`
  SELECT * FROM `sso_ms`.`sso_account_app`;

CREATE TABLE IF NOT EXISTS `settings`.`bak_172_embed_point` LIKE `settings`.`cfg_embed_point`;
INSERT IGNORE INTO `settings`.`bak_172_embed_point`
  SELECT * FROM `settings`.`cfg_embed_point` WHERE `code` = 'ehr.account.default-apps';

-- 1) 按权限码反推补应用授权：角色含 service / wiki 任意有效权限码 => 补该应用授权。
INSERT IGNORE INTO `sso_ms`.`sso_account_app` (`account_id`, `app_id`)
SELECT DISTINCT ar.`account_id`, p.`id`
FROM `sso_ms`.`sso_account_role` ar
JOIN `sso_ms`.`sso_role` r ON r.`id` = ar.`role_id` AND r.`deleted` = 0
JOIN `sso_ms`.`sso_role_permission` rp ON rp.`role_id` = r.`id`
JOIN `sso_ms`.`sso_permission` pm
  ON pm.`id` = rp.`permission_id` AND pm.`deleted` = 0 AND pm.`app_code` IN ('service', 'wiki')
JOIN `sso_ms`.`sso_application` p
  ON p.`code` = pm.`app_code` AND p.`status` = 1 AND p.`deleted` = 0
JOIN `sso_ms`.`sso_account` a ON a.`id` = ar.`account_id` AND a.`deleted` = 0;

-- 2) 新开户默认应用埋点加入 service / wiki，解决增量漏授权。
UPDATE `settings`.`cfg_embed_point`
SET `value` = '{"apps":["sso-center","portal","ehr","forum","meeting","service","wiki"]}',
    `updated_at` = NOW()
WHERE `code` = 'ehr.account.default-apps' AND `deleted` = 0;

SELECT 'service 授权账号数' AS item, COUNT(*) AS cnt
  FROM `sso_ms`.`sso_account_app` aa
  JOIN `sso_ms`.`sso_application` p ON p.`id` = aa.`app_id` AND p.`code` = 'service';
SELECT 'wiki 授权账号数' AS item, COUNT(*) AS cnt
  FROM `sso_ms`.`sso_account_app` aa
  JOIN `sso_ms`.`sso_application` p ON p.`id` = aa.`app_id` AND p.`code` = 'wiki';
SELECT '仍有权限码但无 service 授权' AS item, COUNT(DISTINCT ar.`account_id`) AS cnt
FROM `sso_ms`.`sso_account_role` ar
JOIN `sso_ms`.`sso_role` r ON r.`id` = ar.`role_id` AND r.`deleted` = 0
JOIN `sso_ms`.`sso_role_permission` rp ON rp.`role_id` = r.`id`
JOIN `sso_ms`.`sso_permission` pm
  ON pm.`id` = rp.`permission_id` AND pm.`deleted` = 0 AND pm.`app_code` = 'service'
JOIN `sso_ms`.`sso_application` p ON p.`code` = 'service' AND p.`status` = 1 AND p.`deleted` = 0
JOIN `sso_ms`.`sso_account` a ON a.`id` = ar.`account_id` AND a.`deleted` = 0
LEFT JOIN `sso_ms`.`sso_account_app` aa
  ON aa.`account_id` = ar.`account_id` AND aa.`app_id` = p.`id`
WHERE aa.`account_id` IS NULL;
SELECT '仍有权限码但无 wiki 授权' AS item, COUNT(DISTINCT ar.`account_id`) AS cnt
FROM `sso_ms`.`sso_account_role` ar
JOIN `sso_ms`.`sso_role` r ON r.`id` = ar.`role_id` AND r.`deleted` = 0
JOIN `sso_ms`.`sso_role_permission` rp ON rp.`role_id` = r.`id`
JOIN `sso_ms`.`sso_permission` pm
  ON pm.`id` = rp.`permission_id` AND pm.`deleted` = 0 AND pm.`app_code` = 'wiki'
JOIN `sso_ms`.`sso_application` p ON p.`code` = 'wiki' AND p.`status` = 1 AND p.`deleted` = 0
JOIN `sso_ms`.`sso_account` a ON a.`id` = ar.`account_id` AND a.`deleted` = 0
LEFT JOIN `sso_ms`.`sso_account_app` aa
  ON aa.`account_id` = ar.`account_id` AND aa.`app_id` = p.`id`
WHERE aa.`account_id` IS NULL;
SELECT '默认应用埋点' AS item, `value` AS cnt
  FROM `settings`.`cfg_embed_point` WHERE `code` = 'ehr.account.default-apps' AND `deleted` = 0;
SELECT 'result' AS item, 'PROD-OK' AS cnt;
