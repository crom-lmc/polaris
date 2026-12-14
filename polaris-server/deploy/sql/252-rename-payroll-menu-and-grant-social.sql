-- 252 发薪管理改名为薪资管理 + 社保配置并入该菜单（2026-12-13）
-- 需求：左侧菜单「发薪管理」改为「薪资管理」；社保配置作为该菜单下的页签，所有能进薪资管理的人员都可维护。
-- 说明：菜单名来自 sso_permission.name（/api/auth/me 动态构建），只改展示名，不改权限码 payroll，避免影响后端 @Permit 与既有授权。
-- 幂等：固定 ID + INSERT IGNORE + UPDATE 重复执行无副作用；只新增授权，不收窄任何角色。
-- 执行库：sso_ms。

USE sso_ms;

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 备份受影响的角色授权
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `bak_252_sso_role_permission` LIKE `sso_role_permission`;
INSERT IGNORE INTO `bak_252_sso_role_permission`
SELECT rp.* FROM `sso_role_permission` rp
JOIN `sso_permission` p ON p.id = rp.permission_id AND p.deleted = 0
WHERE p.app_code = 'ehr' AND p.code IN ('payroll', 'payroll:social:manage');

-- ---------------------------------------------------------------------------
-- 1. 菜单改名：发薪管理 → 薪资管理；社保配置挂在同一个菜单下
-- ---------------------------------------------------------------------------
UPDATE `sso_permission`
SET `name` = '薪资管理',
    `remark` = '薪资档案 + 薪资核算 + 社保配置',
    `updated_at` = NOW()
WHERE `app_code` = 'ehr' AND `code` = 'payroll' AND `deleted` = 0;

-- 社保配置原本已是 payroll 菜单下的按钮权限（247）；这里兜底补建，避免 247 未执行时缺行。
INSERT IGNORE INTO `sso_permission`
(`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES (2026131300000001020,'payroll:social:manage','社保配置',2,2026131300000001001,9,
        '按城市（必填）/部门（可选）配置社保基数与个人比例',NOW(),NOW(),0,'ehr');

-- 页签名称统一为「社保配置」（原「维护社保配置」）
UPDATE `sso_permission`
SET `name` = '社保配置', `updated_at` = NOW()
WHERE `app_code` = 'ehr' AND `code` = 'payroll:social:manage' AND `deleted` = 0;

-- ---------------------------------------------------------------------------
-- 2. 授权：凡是能看到「薪资管理」菜单的角色，都补上社保配置权限
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT DISTINCT rp.role_id, p.id
FROM `sso_role_permission` rp
JOIN `sso_permission` menu ON menu.id = rp.permission_id
    AND menu.app_code = 'ehr' AND menu.code = 'payroll' AND menu.deleted = 0
JOIN `sso_permission` p ON p.app_code = 'ehr' AND p.code = 'payroll:social:manage' AND p.deleted = 0
JOIN `sso_role` r ON r.id = rp.role_id AND r.deleted = 0;

-- ---------------------------------------------------------------------------
-- 3. 核对
-- ---------------------------------------------------------------------------
SELECT id, code, name, type, parent_id
FROM `sso_permission`
WHERE `app_code` = 'ehr' AND `code` IN ('payroll','payroll:social:manage') AND `deleted` = 0;

SELECT p.code,
       (SELECT COUNT(*) FROM `sso_role_permission` rp WHERE rp.permission_id = p.id) AS role_cnt
FROM `sso_permission` p
WHERE p.app_code = 'ehr' AND p.code IN ('payroll','payroll:social:manage') AND p.deleted = 0;

SELECT '252 rename payroll menu and grant social done' AS result;
