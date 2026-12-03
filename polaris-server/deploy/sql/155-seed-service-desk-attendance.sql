-- 155-seed-service-desk-attendance.sql
-- 服务台 12 人考勤与年假造数（依赖 154 段的 12 名员工，幂等）：
--   1) 打卡区间 2022-01-01 ~ 2026-12-01，只在工作日（ehr_work_calendar.is_workday=1）生成，
--      全部「正常打卡」：上班 08:50~08:59、下班 18:00~18:09，status=NORMAL、无迟到早退；
--   2) 每天 1 条 ehr_attendance_daily + 上班/下班 2 条 ehr_attendance_punch；
--   3) 按月生成 ehr_attendance_month（should_days/actual_days 按当月工作日数，confirmed=1）；
--   4) 年假只生成本年 2026：这 12 人均 2022 年前入职，按现行规则工龄<10 年给 5 天，
--      total_days=5、used_days=0（年假额度存在即可，不生成请假单/审批）；
--   5) 固定且不冲突 ID 段：daily 8.10e18+ / punch 8.20e18+ / month 8.30e18+ / quota 8.40e18+；
--      先备份、按员工+日期/月唯一键 INSERT IGNORE，可重复执行。
-- 执行库：ehr，106 MySQL。中文 SQL --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE ehr;

CREATE TABLE IF NOT EXISTS bak_155_attendance_daily AS SELECT * FROM ehr_attendance_daily WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_155_attendance_punch AS SELECT * FROM ehr_attendance_punch WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_155_attendance_month AS SELECT * FROM ehr_attendance_month WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_155_leave_quota AS SELECT * FROM ehr_leave_quota WHERE 1 = 0;

-- 目标员工（154 段服务台 12 人）
DROP TEMPORARY TABLE IF EXISTS tmp155_emp;
CREATE TEMPORARY TABLE tmp155_emp (
  employee_id BIGINT NOT NULL PRIMARY KEY,
  org_code VARCHAR(32) NOT NULL,
  hire_date DATE NOT NULL,
  seq INT NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp155_emp (employee_id, org_code, hire_date, seq)
SELECT x.id, x.org_code, x.hire_date, x.rn
FROM (
  SELECT id, org_code, hire_date, @e155 := @e155 + 1 rn
  FROM (SELECT id, org_code, hire_date FROM ehr_employee
        WHERE id BETWEEN 7100000000000010000 AND 7100000000000010999 AND deleted = 0
        ORDER BY id) t, (SELECT @e155 := 0) v
) x;

-- 工作日期池（2022-01-01 ~ 2026-12-01 的工作日）
DROP TEMPORARY TABLE IF EXISTS tmp155_day;
CREATE TEMPORARY TABLE tmp155_day (
  d DATE NOT NULL PRIMARY KEY,
  rn INT NOT NULL
) ENGINE=InnoDB;
SET @rn155 := 0;
INSERT INTO tmp155_day (d, rn)
SELECT c.work_date, @rn155 := @rn155 + 1
FROM ehr_work_calendar c
WHERE c.is_workday = 1
  AND c.work_date BETWEEN '2022-01-01' AND '2026-12-01'
ORDER BY c.work_date;

-- 员工×工作日明细（正常打卡）
DROP TEMPORARY TABLE IF EXISTS tmp155_detail;
CREATE TEMPORARY TABLE tmp155_detail (
  employee_id BIGINT NOT NULL,
  org_code VARCHAR(32) NOT NULL,
  d DATE NOT NULL,
  first_in DATETIME NOT NULL,
  last_out DATETIME NOT NULL,
  PRIMARY KEY (employee_id, d)
) ENGINE=InnoDB;
INSERT INTO tmp155_detail (employee_id, org_code, d, first_in, last_out)
SELECT e.employee_id, e.org_code, c.d,
       DATE_ADD(c.d, INTERVAL (530 + MOD(e.seq + c.rn, 10)) MINUTE),
       DATE_ADD(c.d, INTERVAL (1080 + MOD(e.seq + c.rn, 10)) MINUTE)
FROM tmp155_emp e
JOIN tmp155_day c ON 1 = 1;

-- 1. 日结果（status=NORMAL，480 分钟工时，无迟到早退）
SET @id155 := 0;
INSERT IGNORE INTO ehr_attendance_daily
  (id, employee_id, org_code, work_date, rule_id, rule_snapshot, shift_start, shift_end,
   first_in, last_out, late_minutes, early_minutes, absent_minutes, absent_hours,
   work_minutes, overtime_minutes, day_type, status, correction_status, remark,
   deleted, created_at, updated_at)
SELECT 8100000000000000000 + (@id155 := @id155 + 1),
       employee_id, org_code, d, 3751999000000000001,
       '{"code":"DEFAULT","workStart":"09:00","workEnd":"18:00","lateGrace":0,"earlyGrace":0}',
       '09:00:00','18:00:00', first_in, last_out,
       0, 0, 0, 0.00, 480, 0, 'WORKDAY', 'NORMAL', 0, '',
       0, DATE_ADD(d, INTERVAL 1 DAY), DATE_ADD(d, INTERVAL 1 DAY)
FROM tmp155_detail
ORDER BY employee_id, d;

-- 2. 打卡流水（每人每天 2 条：IN / OUT）
-- IN 段 8.20e18+ / OUT 段 8.25e18+，两段独立编号互不交错。
SET @pid155 := 0;
INSERT IGNORE INTO ehr_attendance_punch
  (id, employee_id, punch_time, punch_type, source, device_no, location, remark, deleted, created_at)
SELECT 8200000000000000000 + (@pid155 := @pid155 + 1), employee_id, first_in, 'IN', 'DEVICE',
       'MOCK-01', '考勤机', '', 0, DATE_ADD(d, INTERVAL 1 DAY)
FROM tmp155_detail
ORDER BY employee_id, d;
SET @pid155 := 0;
INSERT IGNORE INTO ehr_attendance_punch
  (id, employee_id, punch_time, punch_type, source, device_no, location, remark, deleted, created_at)
SELECT 8250000000000000000 + (@pid155 := @pid155 + 1), employee_id, last_out, 'OUT', 'DEVICE',
       'MOCK-01', '考勤机', '', 0, DATE_ADD(d, INTERVAL 1 DAY)
FROM tmp155_detail
ORDER BY employee_id, d;
-- 3. 月汇总（工作日数=应出勤=实出勤，confirmed=1）
SET @mid155 := 0;
INSERT IGNORE INTO ehr_attendance_month
  (id, employee_id, org_code, month, should_days, actual_days, leave_days, overtime_hours,
   absent_days, late_minutes, early_minutes, absent_hours, work_hours, confirmed,
   unlock_reason, created_at, updated_at)
SELECT 8300000000000000000 + (@mid155 := @mid155 + 1),
       employee_id, org_code, DATE_FORMAT(d, '%Y-%m'),
       COUNT(*), COUNT(*), 0, 0, 0, 0, 0, 0.00, ROUND(COUNT(*) * 480 / 60, 2), 1,
       '', NOW(), NOW()
FROM tmp155_detail
GROUP BY employee_id, org_code, DATE_FORMAT(d, '%Y-%m');

-- 4. 本年年假 2026（均 2022 年前入职，工龄<10 年 = 5 天，未使用）
SET @qid155 := 0;
INSERT IGNORE INTO ehr_leave_quota
  (id, employee_id, org_code, leave_type, year, period_start, period_end, period_no,
   total_days, used_days, frozen_days, carryover_in, carryover_out, carryover_used,
   source, calc_detail, version, deleted, created_at, updated_at)
SELECT 8400000000000000000 + (@qid155 := @qid155 + 1),
       employee_id, org_code, 'ANNUAL', 2026, '2026-01-01', '2026-12-31', 1,
       5.00, 0.00, 0.00, 0.00, 0.00, 0.00, 'MANUAL',
       CONCAT('2022年前入职，2026年工龄<10年，年休假5天（造数，仅本年）'), 0, 0, NOW(), NOW()
FROM tmp155_emp;

SELECT 'daily' label, COUNT(*) cnt FROM ehr_attendance_daily WHERE id BETWEEN 8100000000000000000 AND 8100000000000999999 AND deleted = 0;
SELECT 'punch' label, COUNT(*) cnt FROM ehr_attendance_punch WHERE (id BETWEEN 8200000000000000000 AND 8200000000000999999 OR id BETWEEN 8250000000000000000 AND 8250000000000999999) AND deleted = 0;
SELECT 'month' label, COUNT(*) cnt FROM ehr_attendance_month WHERE id BETWEEN 8300000000000000000 AND 8300000000000999999;
SELECT 'annual_quota' label, COUNT(*) cnt FROM ehr_leave_quota WHERE id BETWEEN 8400000000000000000 AND 8400000000000999999;
SELECT 'abnormal_daily' label, COUNT(*) cnt FROM ehr_attendance_daily WHERE id BETWEEN 8100000000000000000 AND 8100000000000999999 AND status <> 'NORMAL';
SELECT 'result' label, 'PROD-OK' cnt;
