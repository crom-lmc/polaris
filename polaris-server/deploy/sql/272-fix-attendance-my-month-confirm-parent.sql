-- 修复 attendance:my:month-confirm 上级误挂到 Tab 节点（attendance:my, type=3）
-- 症状：编辑该权限保存时报「上级权限必须是菜单类型」；上级下拉只列菜单节点，显示原始 ID
-- 处理：上级改为考勤管理菜单（id=202612090000000046, type=1），与其余考勤按钮一致
-- 幂等：UPDATE 限定 parent_id 原值，重跑不会重复执行
-- 生产库：106 sso_ms，执行前已备份该行到 sso_permission_bak_20261214_patch01

CREATE TABLE IF NOT EXISTS sso_permission_bak_20261214_patch01 AS
SELECT * FROM sso_permission WHERE id = 202612130000000001;

UPDATE sso_permission
SET parent_id = 202612090000000046
WHERE id = 202612130000000001
  AND parent_id = 202612090000000440;

-- 验证：id=202612130000000001 的 parent_id 应为 202612090000000046（考勤管理，type=1）
SELECT id, app_code, code, name, type, parent_id
FROM sso_permission
WHERE id IN (202612130000000001, 202612090000000046, 202612090000000440);
