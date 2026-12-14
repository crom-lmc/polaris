-- 249 薪资档案五项收入明文查看权限（2026-12-13）
-- 需求：薪资档案列表的「基本/岗位/补贴/绩效/工龄」默认打码 ***，有权限时点「查看薪资」看明文；
--       明文接口 /api/ehr/payroll/archives/{id}/sensitive 由后端留 PLAIN 审计。
-- 口径：employee:sensitive:view 现仅 SUPER_ADMIN/EHR_ADMIN 持有，薪资档案还涉及 EHR_STAFF/FINANCE_*，
--       故新增专用 payroll:salary:view，授予薪资管理同款 5 角色；前端两码任一即可显示「查看薪资」。
-- 幂等：固定 ID + INSERT IGNORE；不改 EMPLOYEE_SELF、不收窄任何既有授权。执行库 sso_ms。

USE sso_ms;

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `bak_249_sso_role_permission` LIKE `sso_role_permission`;
INSERT IGNORE INTO `bak_249_sso_role_permission`
SELECT rp.* FROM `sso_role_permission` rp
JOIN `sso_permission` p ON p.id = rp.permission_id AND p.deleted = 0
WHERE p.code = 'payroll:salary:view';

INSERT IGNORE INTO `sso_permission`
(`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES (2026131300000001021,'payroll:salary:view','查看薪资明细',2,2026131300000001001,10,
        '查看薪资档案五项收入明文（后端留 PLAIN 审计）',NOW(),NOW(),0,'ehr');

INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT r.id, p.id FROM `sso_role` r
JOIN `sso_permission` p ON p.app_code='ehr' AND p.code='payroll:salary:view' AND p.deleted=0
WHERE r.code IN ('SUPER_ADMIN','EHR_ADMIN','EHR_STAFF','FINANCE_ADMIN','FINANCE_STAFF') AND r.deleted=0;

-- 核对
SELECT p.id, p.code, GROUP_CONCAT(r.code ORDER BY r.code) roles
FROM sso_permission p
LEFT JOIN sso_role_permission rp ON rp.permission_id = p.id
LEFT JOIN sso_role r ON r.id = rp.role_id AND r.deleted = 0
WHERE p.code = 'payroll:salary:view'
GROUP BY p.id, p.code;
SELECT '249 payroll salary view permission done' AS result;
