-- 彻底移除服务台「值班配置」功能：与分派规则职责重叠，派单已简化为「指定人 + 负责事项 + 负责部门」。
-- 执行库：polaris_service（svc_duty 表）+ sso_ms（权限码与角色授权）。
-- 幂等：表/权限码不存在时不报错；删除前备份 svc_duty 数据与权限行，避免误删不可恢复。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

-- 1) 备份并删除值班排班表（数据在备份表中保留，可回溯）。
-- 用动态 SQL 保证重复执行时源表已不存在也不报错。
SET @svc_duty_exists = (SELECT COUNT(*) FROM `information_schema`.`tables`
                        WHERE `table_schema` = DATABASE() AND `table_name` = 'svc_duty');
SET @svc_duty_backup_sql = IF(@svc_duty_exists > 0,
    'CREATE TABLE IF NOT EXISTS `bak_149_svc_duty` AS SELECT * FROM `svc_duty`',
    'SELECT 1');
PREPARE svc_duty_backup_stmt FROM @svc_duty_backup_sql;
EXECUTE svc_duty_backup_stmt;
DEALLOCATE PREPARE svc_duty_backup_stmt;
DROP TABLE IF EXISTS `svc_duty`;

-- 2) 备份权限码与角色授权，再删除值班配置的菜单/按钮权限及其角色关联。
CREATE TABLE IF NOT EXISTS `sso_ms`.`bak_149_sso_permission_duty` AS
  SELECT * FROM `sso_ms`.`sso_permission`
  WHERE `app_code` = 'service' AND `code` IN ('service:schedule:list', 'service:schedule:edit');

CREATE TABLE IF NOT EXISTS `sso_ms`.`bak_149_sso_role_permission_duty` AS
  SELECT rp.* FROM `sso_ms`.`sso_role_permission` rp
  JOIN `sso_ms`.`sso_permission` p ON p.`id` = rp.`permission_id`
  WHERE p.`app_code` = 'service' AND p.`code` IN ('service:schedule:list', 'service:schedule:edit');

DELETE rp FROM `sso_ms`.`sso_role_permission` rp
  JOIN `sso_ms`.`sso_permission` p ON p.`id` = rp.`permission_id`
  WHERE p.`app_code` = 'service' AND p.`code` IN ('service:schedule:list', 'service:schedule:edit');

DELETE FROM `sso_ms`.`sso_permission`
  WHERE `app_code` = 'service' AND `code` IN ('service:schedule:list', 'service:schedule:edit');

-- 3) 校验：svc_duty 应已不存在，值班权限码应为 0 条。
SELECT COUNT(*) AS duty_permission_left
FROM `sso_ms`.`sso_permission`
WHERE `app_code` = 'service' AND `code` LIKE 'service:schedule:%';
