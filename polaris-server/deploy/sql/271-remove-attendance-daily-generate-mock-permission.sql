-- 271 删除考勤日结果「生成考勤 / 模拟数据」按钮权限（2026-12-14）
-- 需求：删除日结果页的日期控件 + 「生成考勤」「模拟数据」两个按钮，含前端代码、后端接口、权限配置。
-- 后端已删 POST /api/ehr/attendance/daily/generate、AttendanceMockController(POST /api/ehr/attendance/mock/run)
-- 与两个 PermissionCodes 常量；底层 AttendanceDailyService.generate() / AttendanceMockService 保留（每日调度依赖）。
-- 本脚本清理生产库 sso_ms 中这两个按钮权限码及其角色授权，保留 attendance:daily:query 及日结果菜单本身。
-- 幂等：按 code 精确匹配，复跑 0 行；删除前备份 sso_permission / sso_role_permission。执行库 sso_ms。

USE sso_ms;

-- 0) 备份（幂等：表不存在才建，保留首次删除前快照）
CREATE TABLE IF NOT EXISTS sso_permission_bak_20261214_daily AS SELECT * FROM sso_permission WHERE 1=0;
INSERT INTO sso_permission_bak_20261214_daily
  SELECT * FROM sso_permission
  WHERE code IN ('attendance:daily:generate','attendance:daily:mock')
    AND NOT EXISTS (SELECT 1 FROM sso_permission_bak_20261214_daily b WHERE b.id=sso_permission.id);
CREATE TABLE IF NOT EXISTS sso_role_permission_bak_20261214_daily AS SELECT * FROM sso_role_permission WHERE 1=0;
INSERT INTO sso_role_permission_bak_20261214_daily
  SELECT rp.* FROM sso_role_permission rp JOIN sso_permission p ON p.id=rp.permission_id
  WHERE p.code IN ('attendance:daily:generate','attendance:daily:mock')
    AND NOT EXISTS (SELECT 1 FROM sso_role_permission_bak_20261214_daily b WHERE b.role_id=rp.role_id AND b.permission_id=rp.permission_id);

-- 1) 删除角色授权（只删这两个权限码的授权，不动其它）
DELETE rp FROM sso_role_permission rp
  JOIN sso_permission p ON p.id=rp.permission_id
  WHERE p.code IN ('attendance:daily:generate','attendance:daily:mock');

-- 2) 删除权限定义本身
DELETE FROM sso_permission WHERE code IN ('attendance:daily:generate','attendance:daily:mock');

-- 3) 核对：应为 0 行
SELECT 'remain permission' k, COUNT(*) n FROM sso_permission WHERE code IN ('attendance:daily:generate','attendance:daily:mock');
SELECT 'remain role_permission' k, COUNT(*) n FROM sso_role_permission rp JOIN sso_permission p ON p.id=rp.permission_id WHERE p.code IN ('attendance:daily:generate','attendance:daily:mock');
SELECT 'kept daily perms' k, code FROM sso_permission WHERE code LIKE 'attendance:daily:%' ORDER BY code;
