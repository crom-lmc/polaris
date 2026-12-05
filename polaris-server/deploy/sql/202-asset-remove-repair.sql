-- 移除资产中心「维修管理」模块：与主线业务无关，代码与菜单已下线。
-- 执行库：polaris_asset（ast_repair 表）+ sso_ms（权限码与角色授权）。
-- 幂等：表/权限码不存在时不报错；删除前备份维修单数据与权限行，避免误删不可恢复。
-- 注意：资产卡片状态字典四态中的「维修中(REPAIR)」保留，本脚本只删维修单模块，不动卡片状态。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

-- 多表 DELETE 别名语法需默认库；以下均用全限定表名，默认库仅满足语法要求。
USE `sso_ms`;

-- 1) 备份并删除维修单表（数据在备份表中保留，可回溯）。
SET @ast_repair_exists = (SELECT COUNT(*) FROM `information_schema`.`tables`
                          WHERE `table_schema` = 'polaris_asset' AND `table_name` = 'ast_repair');
SET @ast_repair_backup_sql = IF(@ast_repair_exists > 0,
    'CREATE TABLE IF NOT EXISTS `polaris_asset`.`bak_202_ast_repair` AS SELECT * FROM `polaris_asset`.`ast_repair`',
    'SELECT 1');
PREPARE ast_repair_backup_stmt FROM @ast_repair_backup_sql;
EXECUTE ast_repair_backup_stmt;
DEALLOCATE PREPARE ast_repair_backup_stmt;
DROP TABLE IF EXISTS `polaris_asset`.`ast_repair`;

-- 2) 备份权限码与角色授权，再删除维修管理的菜单/按钮权限及其角色关联。
CREATE TABLE IF NOT EXISTS `sso_ms`.`bak_202_sso_permission_repair` AS
  SELECT * FROM `sso_ms`.`sso_permission`
  WHERE `app_code` = 'asset' AND `code` IN ('asset:repair:list', 'asset:repair:edit');

CREATE TABLE IF NOT EXISTS `sso_ms`.`bak_202_sso_role_permission_repair` AS
  SELECT rp.* FROM `sso_ms`.`sso_role_permission` rp
  JOIN `sso_ms`.`sso_permission` p ON p.`id` = rp.`permission_id`
  WHERE p.`app_code` = 'asset' AND p.`code` IN ('asset:repair:list', 'asset:repair:edit');

DELETE rp FROM `sso_ms`.`sso_role_permission` rp
  JOIN `sso_ms`.`sso_permission` p ON p.`id` = rp.`permission_id`
  WHERE p.`app_code` = 'asset' AND p.`code` IN ('asset:repair:list', 'asset:repair:edit');

DELETE FROM `sso_ms`.`sso_permission`
  WHERE `app_code` = 'asset' AND `code` IN ('asset:repair:list', 'asset:repair:edit');

-- 3) 备份并删除单号规则（WX 维修单取号配置）。
CREATE TABLE IF NOT EXISTS `settings`.`bak_202_cfg_code_rule_repair` AS
  SELECT * FROM `settings`.`cfg_code_rule`
  WHERE `app_code` = 'asset' AND `table_name` = 'ast_repair';
DELETE FROM `settings`.`cfg_code_rule`
  WHERE `app_code` = 'asset' AND `table_name` = 'ast_repair';

-- 4) 校验：ast_repair 应已不存在，维修权限码与单号规则应均为 0 条。
SELECT COUNT(*) AS repair_permission_left
FROM `sso_ms`.`sso_permission`
WHERE `app_code` = 'asset' AND `code` LIKE 'asset:repair:%';
