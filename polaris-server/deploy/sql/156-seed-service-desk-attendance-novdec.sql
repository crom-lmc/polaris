-- 156-seed-service-desk-attendance-novdec.sql
-- 补齐服务台 12 人 2026-11-01 ~ 2026-12-01 的正常打卡（依赖 154 段 12 名员工，幂等）。
-- 背景：线上 ehr_work_calendar 工作日历只维护到 2026-10-31，155 段据日历生成的打卡
--       截止 2026-10-30；用户口径要求覆盖到 2026-12-01，故补本段。
-- 口径：
--   1) 不修改全局工作日历（避免污染共享主数据）；11-12 月无法定节假日，工作日用周一至周五；
--   2) 正常打卡：上班 08:50~08:59、下班 18:00~18:09，status=NORMAL、无迟到早退；
--   3) 每天 1 条 daily + 2 条 punch（IN/OUT），按月生成 month（should/actual 按当月工作日数）；
--   4) 年假 2026 已在 155 段生成，本段不重复；
--   5) 固定且不冲突 ID 段：daily 8.50e18+ / punch IN 8.60e18+ / punch OUT 8.65e18+ /
--      month 8.70e18+（均经线上只读核对为空闲）；先备份、按员工+日期/月唯一键 INSERT IGNORE，可重复执行。
-- 执行库：ehr，106 MySQL 5.7。中文 SQL --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE ehr;

CREATE TABLE IF NOT EXISTS bak_156_attendance_daily AS SELECT * FROM ehr_attendance_daily WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_156_attendance_punch AS SELECT * FROM ehr_attendance_punch WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_156_attendance_month AS SELECT * FROM ehr_attendance_month WHERE 1 = 0;
INSERT IGNORE INTO bak_156_attendance_daily SELECT * FROM ehr_attendance_daily WHERE id BETWEEN 8500000000000000000 AND 8500000000000999999;
INSERT IGNORE INTO bak_156_attendance_punch SELECT * FROM ehr_attendance_punch WHERE (id BETWEEN 8600000000000000000 AND 8600000000000999999 OR id BETWEEN 8650000000000000000 AND 8650000000000999999);
INSERT IGNORE INTO bak_156_attendance_month SELECT * FROM ehr_attendance_month WHERE id BETWEEN 8700000000000000000 AND 8700000000000999999;

-- 目标员工（154 段服务台 12 人）
DROP TEMPORARY TABLE IF EXISTS tmp156_emp;
CREATE TEMPORARY TABLE tmp156_emp (
  employee_id BIGINT NOT NULL PRIMARY KEY,
  org_code VARCHAR(32) NOT NULL,
  seq INT NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp156_emp (employee_id, org_code, seq)
SELECT x.id, x.org_code, x.rn
FROM (
  SELECT id, org_code, @e156 := @e156 + 1 rn
  FROM (SELECT id, org_code FROM ehr_employee
        WHERE id BETWEEN 7100000000000010000 AND 7100000000000010999 AND deleted = 0
        ORDER BY id) t, (SELECT @e156 := 0) v
) x;

-- 日期序列 2026-11-01 ~ 2026-12-01（借日历表行号生成 0..30，MySQL 5.7 无递归 CTE）
DROP TEMPORARY TABLE IF EXISTS tmp156_seq;
CREATE TEMPORARY TABLE tmp156_seq (n INT NOT NULL PRIMARY KEY) ENGINE=InnoDB;
SET @n156 := -1;
INSERT INTO tmp156_seq (n)
SELECT @n156 := @n156 + 1 FROM ehr_work_calendar LIMIT 31;

-- 工作日（周一至周五；11-12 月无法定节假日）
DROP TEMPORARY TABLE IF EXISTS tmp156_day;
CREATE TEMPORARY TABLE tmp156_day (
  d DATE NOT NULL PRIMARY KEY,
  rn INT NOT NULL
) ENGINE=InnoDB;
SET @rn156 := 0;
INSERT INTO tmp156_day (d, rn)
SELECT dd, @rn156 := @rn156 + 1
FROM (
  SELECT DATE_ADD('2026-11-01', INTERVAL n DAY) dd
  FROM tmp156_seq
  WHERE DAYOFWEEK(DATE_ADD('2026-11-01', INTERVAL n DAY)) BETWEEN 2 AND 6
  ORDER BY dd
) t;

-- 员工×工作日明细（正常打卡）
DROP TEMPORARY TABLE IF EXISTS tmp156_detail;
CREATE TEMPORARY TABLE tmp156_detail (
  employee_id BIGINT NOT NULL,
  org_code VARCHAR(32) NOT NULL,
  d DATE NOT NULL,
  first_in DATETIME NOT NULL,
  last_out DATETIME NOT NULL,
  PRIMARY KEY (employee_id, d)
) ENGINE=InnoDB;
INSERT INTO tmp156_detail (employee_id, org_code, d, first_in, last_out)
SELECT e.employee_id, e.org_code, c.d,
       DATE_ADD(c.d, INTERVAL (530 + MOD(e.seq + c.rn, 10)) MINUTE),
       DATE_ADD(c.d, INTERVAL (1080 + MOD(e.seq + c.rn, 10)) MINUTE)
FROM tmp156_emp e
JOIN tmp156_day c ON 1 = 1;

-- 1. 日结果（status=NORMAL，480 分钟工时）
SET @id156 := 0;
INSERT IGNORE INTO ehr_attendance_daily
  (id, employee_id, org_code, work_date, rule_id, rule_snapshot, shift_start, shift_end,
   first_in, last_out, late_minutes, early_minutes, absent_minutes, absent_hours,
   work_minutes, overtime_minutes, day_type, status, correction_status, remark,
   deleted, created_at, updated_at)
SELECT 8500000000000000000 + (@id156 := @id156 + 1),
       employee_id, org_code, d, 3751999000000000001,
       '{"code":"DEFAULT","workStart":"09:00","workEnd":"18:00","lateGrace":0,"earlyGrace":0}',
       '09:00:00','18:00:00', first_in, last_out,
       0, 0, 0, 0.00, 480, 0, 'WORKDAY', 'NORMAL', 0, '',
       0, DATE_ADD(d, INTERVAL 1 DAY), DATE_ADD(d, INTERVAL 1 DAY)
FROM tmp156_detail
ORDER BY employee_id, d;

-- 2. 打卡流水（每人每天 2 条：IN 8.60e18+ / OUT 8.65e18+）
SET @pid156 := 0;
INSERT IGNORE INTO ehr_attendance_punch
  (id, employee_id, punch_time, punch_type, source, device_no, location, remark, deleted, created_at)
SELECT 8600000000000000000 + (@pid156 := @pid156 + 1), employee_id, first_in, 'IN', 'DEVICE',
       'MOCK-01', '考勤机', '', 0, DATE_ADD(d, INTERVAL 1 DAY)
FROM tmp156_detail
ORDER BY employee_id, d;
SET @pid156 := 0;
INSERT IGNORE INTO ehr_attendance_punch
  (id, employee_id, punch_time, punch_type, source, device_no, location, remark, deleted, created_at)
SELECT 8650000000000000000 + (@pid156 := @pid156 + 1), employee_id, last_out, 'OUT', 'DEVICE',
       'MOCK-01', '考勤机', '', 0, DATE_ADD(d, INTERVAL 1 DAY)
FROM tmp156_detail
ORDER BY employee_id, d;

-- 3. 月汇总（11/12 月，工作日数=应出勤=实出勤，confirmed=1）
SET @mid156 := 0;
INSERT IGNORE INTO ehr_attendance_month
  (id, employee_id, org_code, month, should_days, actual_days, leave_days, overtime_hours,
   absent_days, late_minutes, early_minutes, absent_hours, work_hours, confirmed,
   unlock_reason, created_at, updated_at)
SELECT 8700000000000000000 + (@mid156 := @mid156 + 1),
       employee_id, org_code, DATE_FORMAT(d, '%Y-%m'),
       COUNT(*), COUNT(*), 0, 0, 0, 0, 0, 0.00, ROUND(COUNT(*) * 480 / 60, 2), 1,
       '', NOW(), NOW()
FROM tmp156_detail
GROUP BY employee_id, org_code, DATE_FORMAT(d, '%Y-%m');

SELECT 'daily_novdec' label, COUNT(*) cnt FROM ehr_attendance_daily WHERE id BETWEEN 8500000000000000000 AND 8500000000000999999 AND deleted = 0;
SELECT 'punch_novdec' label, COUNT(*) cnt FROM ehr_attendance_punch WHERE (id BETWEEN 8600000000000000000 AND 8600000000000999999 OR id BETWEEN 8650000000000000000 AND 8650000000000999999) AND deleted = 0;
SELECT 'month_novdec' label, COUNT(*) cnt FROM ehr_attendance_month WHERE id BETWEEN 8700000000000000000 AND 8700000000000999999;
SELECT 'daily_maxdate' label, MAX(work_date) cnt FROM ehr_attendance_daily WHERE employee_id BETWEEN 7100000000000010000 AND 7100000000000010999 AND deleted = 0;
SELECT 'result' label, 'PROD-OK' cnt;
