-- ============================================================================
-- 297 - 资产领用归还 / 调拨管理接入 App：补齐自助用户只读与本人操作权限
--
-- 背景：App 的「领用归还」「调拨管理」与 PC 共用 /api/asset/uses、/api/asset/transfers。
--       141 初始化时 ASSET_USER 只有领用归还，调拨只给资产管理员；普通员工
--       （EMPLOYEE_SELF）缺少调拨权限，无法在 App 上发起/接收调拨。
--       本脚本按自助口径补授权，不改服务端「只能本人归还 / 只能接收人确认」的校验。
--
-- 幂等：INSERT IGNORE。
-- 生效：account 服务重启刷新权限快照后，新令牌下发；已登录用户重新登录或等令牌刷新。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 297-asset-use-transfer-app-permissions.sql
-- ============================================================================

USE `sso_ms`;

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM `sso_ms`.`sso_role` r
  JOIN `sso_ms`.`sso_permission` p
    ON p.`app_code`='asset' AND p.`deleted`=0
   AND p.`code` IN ('asset:card:list','asset:use:list','asset:use:edit',
                    'asset:transfer:list','asset:transfer:edit')
 WHERE r.`deleted`=0
   AND r.`code` IN ('EMPLOYEE_SELF','ASSET_USER','ASSET_STAFF','ASSET_ADMIN','SUPER_ADMIN');
