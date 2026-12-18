-- 306-ehr-attendance-day-cutoff.sql
-- 考勤日切点：配置「一天从几点算起」。默认 6 点，即凌晨 6:00 前的打卡/流水归属前一考勤日。
-- 例如 2026-12-18 01:30 打卡算到 2026-12-17；06:00 及之后算当天。
-- 值为裸数字（0-23），0 表示按自然日（0 点换日）。可视化配置：settings 管理端 → 埋点配置 → 考勤管理。
-- 后端统一读埋点 ehr.attendance.day-cutoff.hour（AttendanceDayServiceImpl），
-- 影响打卡落库归日、日/月汇总捞流水区间、补卡归日、模拟打卡、App「今日打卡」口径。

-- 幂等：先备份相关埋点行，再用固定 ID + code 唯一键 INSERT IGNORE
-- 注意：固定 ID 需避开已占用段（...009~011 已被 forum 使用），本脚本用 ...012。
CREATE TABLE IF NOT EXISTS settings.bak_306_embed_day_cutoff AS
  SELECT * FROM settings.cfg_embed_point WHERE code = 'ehr.attendance.day-cutoff.hour';

INSERT IGNORE INTO settings.cfg_embed_point
  (`id`, `code`, `app_code`, `module`, `name`, `value`, `built_in`, `sort`, `deleted`, `created_at`, `updated_at`)
SELECT 2026111100000000012, 'ehr.attendance.day-cutoff.hour', 'ehr', '考勤管理',
   '考勤日切点（点）', '6', 1, 9, 0, NOW(), NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_embed_point WHERE code = 'ehr.attendance.day-cutoff.hour');

-- 验证
SELECT id, code, app_code, module, name, value FROM settings.cfg_embed_point
WHERE code = 'ehr.attendance.day-cutoff.hour';
