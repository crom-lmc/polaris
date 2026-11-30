-- 114-ehr-resign-regularize-view-all.sql
-- 离职/转正自助页增加「我的 / 全部」页签：新增独立查看全部权限，并授权给 HR 与部门负责人。
-- 口径：
--   1. resign:view-all / regularize:view-all 挂在各自的离职申请、转正申请菜单下，属于按钮级权限。
--   2. 「全部」页签仍走 dataScopeService.applyOrgScope，HR 看全公司、负责人看本部门及下级。
--   3. approval:resign:view-all 是审批中心历史入口的权限码，本脚本一并补授给 HR / 负责人，避免两个入口口径不一致。
-- 幂等：权限/授权全部 INSERT IGNORE；备份表仅首建，重复执行不会产生重复备份行（依赖原表唯一键）。

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 备份将被影响的角色授权（只备份本次会新增的目标行）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sso_ms.bak_114_sso_role_permission LIKE sso_ms.sso_role_permission;
INSERT IGNORE INTO sso_ms.bak_114_sso_role_permission
SELECT rp.*
FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_role r ON r.id = rp.role_id AND r.deleted = 0
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id AND p.deleted = 0
WHERE r.code IN ('HR_SPECIALIST','HR_ER','HR_COMP_BENEFIT','HR_RECRUITER','DEPT_MANAGER','SUPER_ADMIN')
  AND p.code IN ('resign:view-all','regularize:view-all','approval:resign:view-all');

-- ---------------------------------------------------------------------------
-- 1. 新增两个独立权限码（父菜单按 app_code + code 动态定位，避免硬编码父 ID）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_permission
    (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
SELECT 2026120100000001151, 'resign:view-all', '查看全部离职申请', 2, p.id, 2,
       '离职申请页「全部」页签；仍受组织数据范围限制', NOW(), NOW(), 0, 'ehr'
FROM sso_ms.sso_permission p
WHERE p.app_code = 'ehr' AND p.code = 'resign' AND p.deleted = 0;

INSERT IGNORE INTO sso_ms.sso_permission
    (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
SELECT 2026120100000001152, 'regularize:view-all', '查看全部转正申请', 2, p.id, 2,
       '转正申请页「全部」页签；仍受组织数据范围限制', NOW(), NOW(), 0, 'ehr'
FROM sso_ms.sso_permission p
WHERE p.app_code = 'ehr' AND p.code = 'regularize' AND p.deleted = 0;

-- ---------------------------------------------------------------------------
-- 2. 授权：HR 全角色 + 部门负责人 + 超管
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_ms.sso_role r
JOIN sso_ms.sso_permission p ON p.app_code = 'ehr'
    AND p.code IN ('resign:view-all','regularize:view-all','approval:resign:view-all')
    AND p.deleted = 0
WHERE r.code IN ('HR_SPECIALIST','HR_ER','HR_COMP_BENEFIT','HR_RECRUITER','DEPT_MANAGER','SUPER_ADMIN')
  AND r.deleted = 0;

-- ---------------------------------------------------------------------------
-- 3. 校验（执行后手工核对：两个新权限各 6 条授权；approval:resign:view-all 覆盖 HR/负责人）
-- ---------------------------------------------------------------------------
-- SELECT p.code, GROUP_CONCAT(r.code ORDER BY r.code) roles
-- FROM sso_ms.sso_role_permission rp
-- JOIN sso_ms.sso_role r ON r.id = rp.role_id AND r.deleted = 0
-- JOIN sso_ms.sso_permission p ON p.id = rp.permission_id AND p.deleted = 0
-- WHERE p.code IN ('resign:view-all','regularize:view-all','approval:resign:view-all')
-- GROUP BY p.code;
