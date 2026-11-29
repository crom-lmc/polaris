-- 78-meeting-role-grant.sql
-- 新建 MEETING_STAFF（会议专员）并授权给运营中心 20 人
-- 背景：meeting 已有 MEETING_ADMIN/MEETING_USER 两个角色但 0 人持有，
--       前端角色列表按数据范围过滤（只显示该范围内账号实际持有的角色），故看不到。
-- 口径：
--   新角色 MEETING_STAFF 权限参照 MEETING_USER 的 7 个常规码，不含会议室维护与管理视角
--   授权范围：运营中心 XC00010008（本级 1 + 用户运营/内容运营/数据运营/运营管理 4 部门共 20 人）
--   关联键：ehr_employee.account_id = sso_account.id（存量老账号 user_id 多为空，不可用 user_id）
--   幂等：INSERT IGNORE；过滤 status<>60 排除离职
-- 执行前需备份 sso_ms 角色/账号角色表

-- ---------------------------------------------------------------------------
-- 1. 新建角色
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_role (id, code, app_code, name, remark, created_at, updated_at, deleted) VALUES
(2026112900000000903, 'MEETING_STAFF', 'meeting', '会议专员', '运营中心：会议室预定、签到、我的预定、爽约与概览查询', NOW(), NOW(), 0);

-- ---------------------------------------------------------------------------
-- 2. 角色权限：从现有 MEETING_USER 原样复制（7 码常规权限）
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT 2026112900000000903, rp.permission_id
FROM sso_ms.sso_role r
JOIN sso_ms.sso_role_permission rp ON rp.role_id = r.id
WHERE r.code = 'MEETING_USER' AND r.deleted = 0;

-- ---------------------------------------------------------------------------
-- 3. 运营中心 20 人授予 MEETING_STAFF
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO sso_ms.sso_account_role (account_id, role_id)
SELECT a.id, 2026112900000000903
FROM ehr.ehr_employee e
JOIN sso_ms.sso_account a ON a.id = e.account_id AND a.deleted = 0
WHERE e.deleted = 0
  AND e.status <> 60
  AND e.org_code LIKE 'XC00010008%';
