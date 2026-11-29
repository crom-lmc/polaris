-- 收付款计划拆分为「付款计划 / 收款计划」二级菜单（2026-11-29）
-- 幂等可重复执行。菜单定义同时写入 PermissionConstants.CONTRACT_BUILTIN（sso-account 重启自动补齐），
-- 本脚本让存量库无需重启账号服务即可下发新菜单并完成角色授权。
-- 接口 @Permit 仍用父码 contract:payment:list / contract:payment:edit，故父码保留并继续授权；
-- 两个子菜单只控制可见性与路由，不替换接口权限码，避免复制接口/表。

UPDATE `sso_ms`.`sso_permission`
   SET `name` = '收付款计划', `updated_at` = NOW()
 WHERE `code` = 'contract:payment:list' AND `app_code` = 'contract' AND `deleted` = 0
   AND `name` <> '收付款计划';

INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 2026112900000000833, 'contract:payment:purchase:list', '付款计划', 1, m.`id`, 1,
       '', NOW(), NOW(), 0, 'contract'
  FROM `sso_ms`.`sso_permission` m
 WHERE m.`code` = 'contract:payment:list' AND m.`app_code` = 'contract' AND m.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sso_ms`.`sso_permission` p
                   WHERE p.`code` = 'contract:payment:purchase:list' AND p.`app_code` = 'contract');

INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 2026112900000000834, 'contract:payment:sales:list', '收款计划', 1, m.`id`, 2,
       '', NOW(), NOW(), 0, 'contract'
  FROM `sso_ms`.`sso_permission` m
 WHERE m.`code` = 'contract:payment:list' AND m.`app_code` = 'contract' AND m.`deleted` = 0
  AND NOT EXISTS (SELECT 1 FROM `sso_ms`.`sso_permission` p
                   WHERE p.`code` = 'contract:payment:sales:list' AND p.`app_code` = 'contract');

-- 父菜单 + 两个子菜单 + 现有按钮一起授予合同角色，避免子菜单可见但接口 403
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code` = 'contract'
 AND p.`code` IN ('contract:payment:list','contract:payment:purchase:list','contract:payment:sales:list',
                  'contract:payment:edit','contract:payment:attachment:upload')
 AND p.`deleted` = 0
WHERE r.`code` IN ('CONTRACT_ADMIN','CONTRACT_USER','SUPER_ADMIN') AND r.`deleted` = 0;

SELECT 'contract payment plan menu split done' AS result;
