-- 「资产卡片」菜单改名为「资产管理」：权限码 asset:card:list 不变，只改显示名。
-- BootstrapInitializer.seedPermissions 对已存在的权限码「保留不动」，故必须显式 UPDATE 数据库菜单名。
-- 幂等：WHERE 带新名条件，重复执行不影响；执行前备份原权限行。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

CREATE TABLE IF NOT EXISTS `sso_ms`.`bak_203_sso_permission_card_rename` AS
  SELECT * FROM `sso_ms`.`sso_permission`
  WHERE `app_code` = 'asset' AND `code` = 'asset:card:list';

UPDATE `sso_ms`.`sso_permission`
  SET `name` = '资产管理', `updated_at` = NOW()
  WHERE `app_code` = 'asset' AND `code` = 'asset:card:list' AND `name` <> '资产管理';

-- 校验：应为 1 行，名称=资产管理
SELECT `code`, `name` FROM `sso_ms`.`sso_permission`
WHERE `app_code` = 'asset' AND `code` = 'asset:card:list';
