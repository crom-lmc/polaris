-- 批次 222：打卡记录拆分为「我的」与「全部」
-- 1) 父级 Tab attendance:punches（打卡记录）保持原授权不变；
--    新增两个子 Tab：attendance:punches:mine（我的，员工自助）与 attendance:punches:all（全部，沿用原授权）。
-- 2) 原按钮 attendance:punches:create 文案由「手工补录」改为「补卡」，授权给员工自助角色；
--    补卡接口服务端强制只能给当前登录人补卡（除非有「全部」权限）。
-- 幂等：固定 ID + INSERT IGNORE；执行前备份相关授权。

USE sso_ms;

CREATE TABLE IF NOT EXISTS bak_222_sso_permission AS SELECT * FROM sso_permission WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_222_sso_role_permission AS SELECT * FROM sso_role_permission WHERE 1 = 0;

INSERT INTO bak_222_sso_permission
SELECT p.* FROM sso_permission p
WHERE p.code IN ('attendance:punches', 'attendance:punches:create',
                 'attendance:punches:mine', 'attendance:punches:all')
  AND NOT EXISTS (SELECT 1 FROM bak_222_sso_permission b WHERE b.id = p.id);

INSERT INTO bak_222_sso_role_permission
SELECT rp.* FROM sso_role_permission rp
JOIN sso_permission p ON p.id = rp.permission_id
WHERE p.code IN ('attendance:punches', 'attendance:punches:create')
  AND NOT EXISTS (SELECT 1 FROM bak_222_sso_role_permission b
                  WHERE b.role_id = rp.role_id AND b.permission_id = rp.permission_id);

-- 按钮改名（仅改未在权限设计器中人工改过的名称）
UPDATE sso_permission
SET name = '补卡', remark = '员工自助在「我的打卡记录」页签补卡', updated_at = NOW()
WHERE code = 'attendance:punches:create' AND IFNULL(name, '') <> '补卡';

-- 两个子 Tab 挂在原「打卡记录」Tab 下（id=202612090000000442）
INSERT IGNORE INTO `sso_permission`
(`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`deleted`,`created_at`,`updated_at`,`app_code`)
VALUES
(202612140000000001,'attendance:punches:mine','我的打卡记录',3,202612090000000442,0,
 '员工自助角色：只能查看本人打卡记录并补卡',0,NOW(),NOW(),'ehr'),
(202612140000000002,'attendance:punches:all','全部打卡记录',3,202612090000000442,1,
 '沿用原「打卡记录」权限：可查看全部员工的打卡记录',0,NOW(),NOW(),'ehr');

-- 「全部」授权 = 当前拥有「打卡记录」权限的角色，一个不多一个不少
INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT rp.role_id, 202612140000000002
FROM sso_role_permission rp
WHERE rp.permission_id = 202612090000000442;

-- 「我的」授权 = 原「打卡记录」角色（HR 也可看自己）+ 员工自助角色
INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT rp.role_id, 202612140000000001
FROM sso_role_permission rp
WHERE rp.permission_id = 202612090000000442;

INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT r.id, 202612140000000001
FROM `sso_role` r
WHERE r.code = 'EMPLOYEE_SELF' AND r.deleted = 0;

-- 「补卡」按钮新增授予员工自助角色；已有角色授权不动
INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT r.id, 202612090000000454
FROM `sso_role` r
WHERE r.code = 'EMPLOYEE_SELF' AND r.deleted = 0;

-- ============ 核对 ============
SELECT id, code, name, type, parent_id FROM sso_permission
WHERE code IN ('attendance:punches','attendance:punches:mine','attendance:punches:all','attendance:punches:create');
SELECT p.code, COUNT(*) AS roles
FROM sso_role_permission rp JOIN sso_permission p ON p.id = rp.permission_id
WHERE p.code IN ('attendance:punches','attendance:punches:mine','attendance:punches:all','attendance:punches:create')
GROUP BY p.code;
