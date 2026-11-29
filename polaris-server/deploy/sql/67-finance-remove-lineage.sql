-- ============================================================
-- 财务域下线「数据口径」菜单与功能
-- 背景：该页仅为静态口径说明，无后端接口；用户要求删除菜单与功能。
-- 处理：清角色授权 + 逻辑删除权限码（保留一行 deleted=1 的墓碑，
--       防止尚未更新的 account jar 重启时按内置权限定义把该菜单补回来）。
--       前端路由、页面、权限常量定义已同步移除。
-- 幂等：可重复执行。
-- ============================================================
USE `sso_ms`;

DELETE rp FROM `sso_ms`.`sso_role_permission` rp
JOIN `sso_ms`.`sso_permission` p ON p.`id` = rp.`permission_id`
WHERE p.`app_code` = 'finance' AND p.`code` = 'finance:lineage:view';

UPDATE `sso_ms`.`sso_permission`
SET `deleted` = 1, `updated_at` = NOW()
WHERE `app_code` = 'finance' AND `code` = 'finance:lineage:view';

-- 若已被物理删除，补一条墓碑记录（沿用原 ID，避免唯一键冲突）
INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`) VALUES
  (2026112600000000716,'finance:lineage:view','数据口径（已下线）',1,0,8,'已下线，勿启用',NOW(),NOW(),1,'finance');
