-- 128-seed-ehr-attendance-2022-2026.sql
-- EHR 2022-01-01 ~ 2026-10-31 考勤全链路造数（幂等）
-- 口径：
--   1) 只给该日期在职员工生成：hire_date<=当日 且 (resign_date IS NULL OR resign_date>=当日)，离职人员生成到最后工作日；
--   2) 工作日每天约5人迟到/早退、约30人18:30后下班加班；周末每周约20人休息日加班；两类人群同一哈希桶互斥；
--   3) 加班1:1转调休，8小时=1天，每人每年剩余调休<=10天；2022-2025年假按现行折算规则生成且全部休完，无结转；
--   4) 事假/年假/调休/婚假/产假/陪产假均生成，所有请假和加班均已审批通过并生成完整 settings 审批实例/任务/流水；
--   5) 2022-01~2026-10 员工月汇总全部 confirmed=1；
--   6) 先备份受影响数据，再只删除 2022-01-01~2026-10-31 范围旧数据，按固定 ID 段重生成；可重复执行。
--
-- 固定 ID 段（均小于 MySQL BIGINT 上限 9223372036854775807）：
--   daily 4.000e18+ / punch 4.100e18+ / month 4.200e18+ / overtime 4.300e18+ / correction 4.400e18+
--   leave 4.500e18+ / quota 4.600e18+ / quota_log 4.700e18+
--   appr_instance 9.210e18+ / appr_task 9.215e18+ / appr_action 9.220e18+

SET NAMES utf8mb4;
USE ehr;

SELECT id INTO @hr_account_id FROM sso_ms.sso_account WHERE username = 'wanghaoran' AND deleted = 0 LIMIT 1;
SET @hr_account_id = IFNULL(@hr_account_id, 2119703016825098241);
SELECT id INTO @hr_employee_id FROM ehr.ehr_employee WHERE account_id = @hr_account_id AND deleted = 0 LIMIT 1;
SET @hr_employee_id = IFNULL(@hr_employee_id, 2300000000000000033);

-- ---------------------------------------------------------------------------
-- 1. 临时序列表与工作日历
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_digit;
CREATE TEMPORARY TABLE tmp128_digit (n TINYINT NOT NULL PRIMARY KEY) ENGINE=MEMORY;
INSERT INTO tmp128_digit (n) VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9);

DROP TEMPORARY TABLE IF EXISTS tmp128_seq;
CREATE TEMPORARY TABLE tmp128_seq (n INT NOT NULL PRIMARY KEY) ENGINE=MEMORY;
INSERT INTO tmp128_seq (n) VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9);
INSERT IGNORE INTO tmp128_seq (n)
SELECT d0.n + d1.n * 10 + d2.n * 100 + d3.n * 1000
FROM (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d0
JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d1
JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d2
JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d3
WHERE d0.n + d1.n * 10 + d2.n * 100 + d3.n * 1000 < 2000;

DROP TEMPORARY TABLE IF EXISTS tmp128_holiday_range;
CREATE TEMPORARY TABLE tmp128_holiday_range (
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  holiday_name VARCHAR(64) NOT NULL DEFAULT '',
  is_makeup TINYINT NOT NULL DEFAULT 0
) ENGINE=MEMORY;
INSERT INTO tmp128_holiday_range (start_date, end_date, holiday_name, is_makeup) VALUES
-- 2022
('2022-01-01','2022-01-03','元旦',0),('2022-01-31','2022-02-06','春节',0),
('2022-04-03','2022-04-05','清明节',0),('2022-04-30','2022-05-04','劳动节',0),
('2022-06-03','2022-06-05','端午节',0),('2022-09-10','2022-09-12','中秋节',0),
('2022-10-01','2022-10-07','国庆节',0),
('2022-01-29','2022-01-29','',1),('2022-01-30','2022-01-30','',1),
('2022-04-02','2022-04-02','',1),('2022-04-24','2022-04-24','',1),
('2022-05-07','2022-05-07','',1),('2022-10-08','2022-10-08','',1),('2022-10-09','2022-10-09','',1),
-- 2023
('2022-12-31','2023-01-02','元旦',0),('2023-01-21','2023-01-27','春节',0),
('2023-04-05','2023-04-05','清明节',0),('2023-04-29','2023-05-03','劳动节',0),
('2023-06-22','2023-06-24','端午节',0),('2023-09-29','2023-10-06','国庆节',0),
('2023-01-28','2023-01-28','',1),('2023-02-11','2023-02-11','',1),
('2023-04-23','2023-04-23','',1),('2023-05-06','2023-05-06','',1),
('2023-09-23','2023-09-23','',1),('2023-10-07','2023-10-07','',1),
-- 2024
('2024-01-01','2024-01-01','元旦',0),('2024-02-10','2024-02-17','春节',0),
('2024-04-04','2024-04-06','清明节',0),('2024-05-01','2024-05-05','劳动节',0),
('2024-06-08','2024-06-10','端午节',0),('2024-09-15','2024-09-17','中秋节',0),
('2024-10-01','2024-10-07','国庆节',0),
('2024-02-04','2024-02-04','',1),('2024-02-18','2024-02-18','',1),
('2024-04-07','2024-04-07','',1),('2024-04-28','2024-04-28','',1),('2024-05-11','2024-05-11','',1),
('2024-09-14','2024-09-14','',1),('2024-09-29','2024-09-29','',1),('2024-10-12','2024-10-12','',1),
-- 2025
('2025-01-01','2025-01-01','元旦',0),('2025-01-28','2025-02-04','春节',0),
('2025-04-04','2025-04-06','清明节',0),('2025-05-01','2025-05-05','劳动节',0),
('2025-05-31','2025-06-02','端午节',0),('2025-10-01','2025-10-08','国庆节',0),
('2025-01-26','2025-01-26','',1),('2025-02-08','2025-02-08','',1),
('2025-04-27','2025-04-27','',1),('2025-09-28','2025-09-28','',1),('2025-10-11','2025-10-11','',1),
-- 2026
('2026-01-01','2026-01-03','元旦',0),('2026-02-15','2026-02-23','春节',0),
('2026-04-04','2026-04-06','清明节',0),('2026-05-01','2026-05-05','劳动节',0),
('2026-06-19','2026-06-21','端午节',0),('2026-09-25','2026-09-27','中秋节',0),
('2026-10-01','2026-10-07','国庆节',0),
('2026-01-04','2026-01-04','',1),('2026-02-14','2026-02-14','',1),('2026-02-28','2026-02-28','',1),
('2026-05-09','2026-05-09','',1),('2026-09-20','2026-09-20','',1),('2026-10-10','2026-10-10','',1);

DROP TEMPORARY TABLE IF EXISTS tmp128_holiday;
CREATE TEMPORARY TABLE tmp128_holiday (
  d DATE NOT NULL PRIMARY KEY,
  holiday_name VARCHAR(64) NOT NULL DEFAULT '',
  is_makeup TINYINT NOT NULL DEFAULT 0
) ENGINE=InnoDB;
INSERT IGNORE INTO tmp128_holiday (d, holiday_name, is_makeup)
SELECT DATE_ADD(r.start_date, INTERVAL s.n DAY), r.holiday_name, r.is_makeup
FROM tmp128_holiday_range r
JOIN tmp128_seq s ON DATE_ADD(r.start_date, INTERVAL s.n DAY) <= r.end_date;

DROP TEMPORARY TABLE IF EXISTS tmp128_cal;
CREATE TEMPORARY TABLE tmp128_cal (
  d DATE NOT NULL PRIMARY KEY,
  day_seq INT NOT NULL,
  week_seq INT NOT NULL,
  is_workday TINYINT NOT NULL,
  day_type VARCHAR(16) NOT NULL,
  holiday_name VARCHAR(64) NOT NULL DEFAULT ''
) ENGINE=InnoDB;
INSERT INTO tmp128_cal (d, day_seq, week_seq, is_workday, day_type, holiday_name)
SELECT x.d, x.n + 1, FLOOR(x.n / 7) + 1,
       CASE WHEN IFNULL(h.is_makeup,0) = 1 THEN 1
            WHEN IFNULL(h.holiday_name,'') <> '' THEN 0
            WHEN WEEKDAY(x.d) IN (5,6) THEN 0 ELSE 1 END,
       CASE WHEN IFNULL(h.holiday_name,'') <> '' THEN 'LEGAL_HOLIDAY'
            WHEN IFNULL(h.is_makeup,0) = 1 THEN 'WORKDAY'
            WHEN WEEKDAY(x.d) IN (5,6) THEN 'REST' ELSE 'WORKDAY' END,
       IFNULL(h.holiday_name,'')
FROM (
  SELECT DATE_ADD('2022-01-01', INTERVAL n DAY) d, n
  FROM tmp128_seq
  WHERE n <= DATEDIFF('2026-10-31','2022-01-01')
) x
LEFT JOIN tmp128_holiday h ON h.d = x.d;

-- ---------------------------------------------------------------------------
-- 2. 在职员工-日期池（离职人员保留到最后工作日）
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_emp_cnt;
CREATE TEMPORARY TABLE tmp128_emp_cnt (d DATE NOT NULL PRIMARY KEY, cnt INT NOT NULL) ENGINE=InnoDB;
INSERT INTO tmp128_emp_cnt (d, cnt)
SELECT c.d, COUNT(*)
FROM tmp128_cal c
JOIN ehr.ehr_employee e
  ON e.deleted = 0
 AND e.account_id IS NOT NULL
 AND e.hire_date IS NOT NULL
 AND e.hire_date <= c.d
 AND (e.resign_date IS NULL OR e.resign_date >= c.d)
GROUP BY c.d;

DROP TEMPORARY TABLE IF EXISTS tmp128_emp_day;
CREATE TEMPORARY TABLE tmp128_emp_day (
  d DATE NOT NULL,
  employee_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  emp_no VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  gender TINYINT NOT NULL,
  org_id BIGINT NOT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  first_work_date DATE DEFAULT NULL,
  hire_date DATE DEFAULT NULL,
  resign_date DATE DEFAULT NULL,
  day_seq INT NOT NULL,
  week_seq INT NOT NULL,
  day_type VARCHAR(16) NOT NULL,
  rn INT NOT NULL,
  cnt INT NOT NULL,
  PRIMARY KEY (d, employee_id),
  KEY idx_emp_day_emp (employee_id, d)
) ENGINE=InnoDB;
SET @rn := 0;
SET @cur_d := NULL;
INSERT INTO tmp128_emp_day
SELECT x.d, x.employee_id, x.account_id, x.emp_no, x.name, x.gender, x.org_id, x.org_code,
       x.first_work_date, x.hire_date, x.resign_date, x.day_seq, x.week_seq, x.day_type, x.rn, x.cnt
FROM (
  SELECT c.d, e.id employee_id, e.account_id, e.emp_no, e.name, e.gender, e.org_id, e.org_code,
         e.first_work_date, e.hire_date, e.resign_date, c.day_seq, c.week_seq, c.day_type, ec.cnt,
         @rn := IF(@cur_d = c.d, @rn + 1, 1) rn,
         @cur_d := c.d
  FROM tmp128_cal c
  JOIN tmp128_emp_cnt ec ON ec.d = c.d
  JOIN ehr.ehr_employee e
    ON e.deleted = 0
   AND e.account_id IS NOT NULL
   AND e.hire_date IS NOT NULL
   AND e.hire_date <= c.d
   AND (e.resign_date IS NULL OR e.resign_date >= c.d)
  ORDER BY c.d, e.id
) x;

-- ---------------------------------------------------------------------------
-- 3. 备份并清理本轮将替换的旧数据
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ehr.bak_128_attendance_daily AS SELECT * FROM ehr.ehr_attendance_daily WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_128_attendance_punch AS SELECT * FROM ehr.ehr_attendance_punch WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_128_attendance_month AS SELECT * FROM ehr.ehr_attendance_month WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_128_attendance_correction AS SELECT * FROM ehr.ehr_attendance_correction WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_128_overtime AS SELECT * FROM ehr.ehr_overtime WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_128_leave AS SELECT * FROM ehr.ehr_leave WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_128_leave_quota AS SELECT * FROM ehr.ehr_leave_quota WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_128_leave_quota_log AS SELECT * FROM ehr.ehr_leave_quota_log WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS settings.bak_128_appr_instance AS SELECT * FROM settings.appr_instance WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS settings.bak_128_appr_task AS SELECT * FROM settings.appr_task WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS settings.bak_128_appr_action AS SELECT * FROM settings.appr_action WHERE 1 = 0;

INSERT IGNORE INTO ehr.bak_128_attendance_daily SELECT * FROM ehr.ehr_attendance_daily WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31';
INSERT IGNORE INTO ehr.bak_128_attendance_punch SELECT * FROM ehr.ehr_attendance_punch WHERE punch_time >= '2022-01-01' AND punch_time < '2026-11-01';
INSERT IGNORE INTO ehr.bak_128_attendance_month SELECT * FROM ehr.ehr_attendance_month WHERE month BETWEEN '2022-01' AND '2026-10';
INSERT IGNORE INTO ehr.bak_128_attendance_correction SELECT * FROM ehr.ehr_attendance_correction WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31';
INSERT IGNORE INTO ehr.bak_128_overtime SELECT * FROM ehr.ehr_overtime WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31';
INSERT IGNORE INTO ehr.bak_128_leave SELECT * FROM ehr.ehr_leave WHERE start_date BETWEEN '2022-01-01' AND '2026-10-31';
INSERT IGNORE INTO ehr.bak_128_leave_quota SELECT * FROM ehr.ehr_leave_quota WHERE year BETWEEN 2022 AND 2026;

DROP TEMPORARY TABLE IF EXISTS tmp128_old_biz;
CREATE TEMPORARY TABLE tmp128_old_biz (biz_type VARCHAR(64) NOT NULL, biz_id VARCHAR(64) NOT NULL, PRIMARY KEY (biz_type, biz_id)) ENGINE=InnoDB;
INSERT IGNORE INTO tmp128_old_biz (biz_type, biz_id)
SELECT 'ehr.leave', CAST(id AS CHAR) FROM ehr.ehr_leave WHERE start_date BETWEEN '2022-01-01' AND '2026-10-31'
UNION
SELECT 'ehr.overtime', CAST(id AS CHAR) FROM ehr.ehr_overtime WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31'
UNION
SELECT 'ehr.overtime.hr', CAST(id AS CHAR) FROM ehr.ehr_overtime WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31';

DROP TEMPORARY TABLE IF EXISTS tmp128_old_leave_id;
CREATE TEMPORARY TABLE tmp128_old_leave_id (id BIGINT NOT NULL PRIMARY KEY) ENGINE=InnoDB;
INSERT IGNORE INTO tmp128_old_leave_id SELECT id FROM ehr.ehr_leave WHERE start_date BETWEEN '2022-01-01' AND '2026-10-31';
DROP TEMPORARY TABLE IF EXISTS tmp128_old_quota_id;
CREATE TEMPORARY TABLE tmp128_old_quota_id (id BIGINT NOT NULL PRIMARY KEY) ENGINE=InnoDB;
INSERT IGNORE INTO tmp128_old_quota_id SELECT id FROM ehr.ehr_leave_quota WHERE year BETWEEN 2022 AND 2026;

INSERT IGNORE INTO ehr.bak_128_leave_quota_log
SELECT l.* FROM ehr.ehr_leave_quota_log l
WHERE l.quota_id IN (SELECT id FROM tmp128_old_quota_id)
   OR l.leave_id IN (SELECT id FROM tmp128_old_leave_id);

DROP TEMPORARY TABLE IF EXISTS tmp128_old_inst;
CREATE TEMPORARY TABLE tmp128_old_inst (id BIGINT NOT NULL PRIMARY KEY) ENGINE=InnoDB;
INSERT IGNORE INTO tmp128_old_inst (id)
SELECT i.id
FROM settings.appr_instance i
JOIN tmp128_old_biz b ON b.biz_type = i.biz_type AND b.biz_id = i.biz_id;

INSERT IGNORE INTO settings.bak_128_appr_instance
SELECT i.* FROM settings.appr_instance i JOIN tmp128_old_inst o ON o.id = i.id;
INSERT IGNORE INTO settings.bak_128_appr_task
SELECT t.* FROM settings.appr_task t JOIN tmp128_old_inst o ON o.id = t.instance_id;
INSERT IGNORE INTO settings.bak_128_appr_action
SELECT a.* FROM settings.appr_action a JOIN tmp128_old_inst o ON o.id = a.instance_id;

DELETE t FROM settings.appr_task t JOIN tmp128_old_inst o ON o.id = t.instance_id;
DELETE a FROM settings.appr_action a JOIN tmp128_old_inst o ON o.id = a.instance_id;
DELETE i FROM settings.appr_instance i JOIN tmp128_old_inst o ON o.id = i.id;

DELETE FROM ehr.ehr_leave_quota_log
WHERE quota_id IN (SELECT id FROM tmp128_old_quota_id)
   OR leave_id IN (SELECT id FROM tmp128_old_leave_id);
DELETE FROM ehr.ehr_attendance_correction WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31';
DELETE FROM ehr.ehr_attendance_punch WHERE punch_time >= '2022-01-01' AND punch_time < '2026-11-01';
DELETE FROM ehr.ehr_attendance_daily WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31';
DELETE FROM ehr.ehr_attendance_month WHERE month BETWEEN '2022-01' AND '2026-10';
DELETE FROM ehr.ehr_leave WHERE start_date BETWEEN '2022-01-01' AND '2026-10-31';
DELETE FROM ehr.ehr_leave_quota WHERE year BETWEEN 2022 AND 2026;
DELETE FROM ehr.ehr_overtime WHERE work_date BETWEEN '2022-01-01' AND '2026-10-31';

-- ---------------------------------------------------------------------------
-- 4. 加班记录（工作日30人/天，周末20人/周）
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_overtime;
CREATE TEMPORARY TABLE tmp128_overtime (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  work_date DATE NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  hours DECIMAL(6,2) NOT NULL,
  type VARCHAR(16) NOT NULL,
  reason VARCHAR(255) NOT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  status TINYINT NOT NULL,
  settle_status TINYINT NOT NULL,
  effective_hours DECIMAL(6,2) NOT NULL,
  settled_at DATETIME NOT NULL,
  calc_detail VARCHAR(500) NOT NULL,
  approve_note VARCHAR(255) NOT NULL,
  created_at DATETIME NOT NULL,
  overtime_no VARCHAR(32) DEFAULT NULL,
  cum_hours DECIMAL(6,2) NOT NULL DEFAULT 0.00,
  inst_id BIGINT DEFAULT NULL,
  KEY idx_ot_emp_date (employee_id, work_date),
  KEY idx_ot_month (employee_id, work_date)
) ENGINE=InnoDB;
ALTER TABLE tmp128_overtime AUTO_INCREMENT = 4300000000000000001;

INSERT INTO tmp128_overtime
  (employee_id, account_id, work_date, start_time, end_time, hours, type, reason, org_code,
   status, settle_status, effective_hours, settled_at, calc_detail, approve_note, created_at)
SELECT ed.employee_id, ed.account_id, ed.d, '18:30:00',
       DATE_ADD(ed.d, INTERVAL (18 * 60 + 30 + CAST((0.5 + MOD(ed.rn + ed.day_seq, 6) * 0.5) * 60 AS UNSIGNED)) MINUTE),
       (0.5 + MOD(ed.rn + ed.day_seq, 6) * 0.5), 'NORMAL', '工作日18:30后下班，加班申请', ed.org_code,
       1, 1, (0.5 + MOD(ed.rn + ed.day_seq, 6) * 0.5), DATE_ADD(ed.d, INTERVAL 2 DAY),
       '工作日18:30后下班，1:1转调休', '审批通过', DATE_ADD(ed.d, INTERVAL 1 DAY)
FROM tmp128_emp_day ed
WHERE ed.day_type = 'WORKDAY'
  AND MOD(ed.rn + ed.day_seq * 19, ed.cnt) BETWEEN 5 AND 34
ORDER BY ed.d, ed.employee_id;

INSERT INTO tmp128_overtime
  (employee_id, account_id, work_date, start_time, end_time, hours, type, reason, org_code,
   status, settle_status, effective_hours, settled_at, calc_detail, approve_note, created_at)
SELECT ed.employee_id, ed.account_id, ed.d, '10:00:00',
       DATE_ADD(ed.d, INTERVAL (10 * 60 + CAST((4 + MOD(ed.rn + ed.week_seq, 4) * 2) * 60 AS UNSIGNED)) MINUTE),
       (4 + MOD(ed.rn + ed.week_seq, 4) * 2), 'RESTDAY', '周末加班支持项目交付', ed.org_code,
       1, 1, (4 + MOD(ed.rn + ed.week_seq, 4) * 2), DATE_ADD(ed.d, INTERVAL 2 DAY),
       '休息日加班，1:1转调休', '审批通过', DATE_ADD(ed.d, INTERVAL 1 DAY)
FROM tmp128_emp_day ed
WHERE ed.day_type = 'REST'
  AND MOD(ed.rn + ed.week_seq * 23 + IF(DAYOFWEEK(ed.d) = 7, 10, 0), ed.cnt) < 10
ORDER BY ed.d, ed.employee_id;

UPDATE tmp128_overtime
SET overtime_no = CONCAT('OT-', DATE_FORMAT(work_date, '%Y'), '-', LPAD(CAST(id AS CHAR), 19, '0'));

DROP TEMPORARY TABLE IF EXISTS tmp128_ot_cum;
CREATE TEMPORARY TABLE tmp128_ot_cum (
  ot_id BIGINT NOT NULL PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  ym CHAR(7) NOT NULL,
  cum_hours DECIMAL(6,2) NOT NULL,
  KEY idx_otcum_emp_ym (employee_id, ym)
) ENGINE=InnoDB;
SET @last_emp := 0;
SET @last_ym := '';
SET @cum := 0;
INSERT INTO tmp128_ot_cum (ot_id, employee_id, ym, cum_hours)
SELECT s2.id, s2.employee_id, s2.ym, s2.cum_hours
FROM (
  SELECT s.id, s.employee_id, s.ym,
         @cum := IF(@last_emp = s.employee_id AND @last_ym = s.ym, @cum + s.hours, s.hours) cum_hours,
         @last_emp := s.employee_id dummy_emp,
         @last_ym := s.ym dummy_ym
  FROM (
    SELECT id, employee_id, DATE_FORMAT(work_date, '%Y-%m') ym, hours
    FROM tmp128_overtime
    ORDER BY employee_id, work_date, id
  ) s
) s2;
UPDATE tmp128_overtime o JOIN tmp128_ot_cum c ON c.ot_id = o.id SET o.cum_hours = c.cum_hours;

-- ---------------------------------------------------------------------------
-- 5. 年假 / 调休额度
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_emp_year;
CREATE TEMPORARY TABLE tmp128_emp_year (
  employee_id BIGINT NOT NULL,
  y YEAR NOT NULL,
  account_id BIGINT NOT NULL,
  emp_no VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  gender TINYINT NOT NULL,
  birthday DATE DEFAULT NULL,
  org_id BIGINT NOT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  hire_date DATE DEFAULT NULL,
  resign_date DATE DEFAULT NULL,
  first_work_date DATE DEFAULT NULL,
  active_from DATE NOT NULL,
  active_to DATE NOT NULL,
  rn INT NOT NULL,
  PRIMARY KEY (employee_id, y),
  KEY idx_ey_year (y)
) ENGINE=InnoDB;
SET @yrn := 0;
SET @last_year := 0;
INSERT INTO tmp128_emp_year
SELECT x.employee_id, x.y, x.account_id, x.emp_no, x.name, x.gender, x.birthday, x.org_id, x.org_code,
       x.hire_date, x.resign_date, x.first_work_date, x.active_from, x.active_to, x.rn
FROM (
  SELECT e.id employee_id, c.y, e.account_id, e.emp_no, e.name, e.gender, e.birthday, e.org_id, e.org_code,
         e.hire_date, e.resign_date, e.first_work_date, MIN(c.d) active_from, MAX(c.d) active_to,
         @yrn := IF(@last_year = c.y, @yrn + 1, 1) rn,
         @last_year := c.y
  FROM (SELECT d, YEAR(d) y FROM tmp128_cal GROUP BY d, YEAR(d)) c
  JOIN ehr.ehr_employee e
    ON e.deleted = 0 AND e.account_id IS NOT NULL AND e.hire_date IS NOT NULL
   AND e.hire_date <= c.d AND (e.resign_date IS NULL OR e.resign_date >= c.d)
  GROUP BY e.id, c.y, e.account_id, e.emp_no, e.name, e.gender, e.birthday, e.org_id, e.org_code,
           e.hire_date, e.resign_date, e.first_work_date
  ORDER BY c.y, e.id
) x;

DROP TEMPORARY TABLE IF EXISTS tmp128_quota;
CREATE TEMPORARY TABLE tmp128_quota (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  leave_type VARCHAR(32) NOT NULL,
  year INT NOT NULL,
  period_start DATE NOT NULL,
  period_end DATE NOT NULL,
  period_no INT NOT NULL,
  total_days DECIMAL(6,2) NOT NULL,
  used_days DECIMAL(6,2) NOT NULL,
  frozen_days DECIMAL(6,2) NOT NULL,
  carryover_in DECIMAL(6,2) NOT NULL,
  carryover_out DECIMAL(6,2) NOT NULL,
  carryover_used DECIMAL(6,2) NOT NULL,
  carryover_expire_at DATE DEFAULT NULL,
  source VARCHAR(16) NOT NULL,
  calc_detail VARCHAR(500) NOT NULL,
  version INT NOT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  UNIQUE KEY uk_tmp_quota (employee_id, leave_type, year)
) ENGINE=InnoDB;
ALTER TABLE tmp128_quota AUTO_INCREMENT = 4600000000000000001;

INSERT INTO tmp128_quota
  (employee_id, leave_type, year, period_start, period_end, period_no, total_days, used_days,
   frozen_days, carryover_in, carryover_out, carryover_used, source, calc_detail, version, org_code)
SELECT q.employee_id, 'ANNUAL', q.y, STR_TO_DATE(CONCAT(q.y, '-01-01'), '%Y-%m-%d'),
       STR_TO_DATE(CONCAT(q.y, '-12-31'), '%Y-%m-%d'), 1,
       FLOOR((q.weighted / 365) * 2) / 2,
       IF(q.y < 2026, FLOOR((q.weighted / 365) * 2) / 2, FLOOR(FLOOR((q.weighted / 365) * 2) / 2 * 0.6 * 2) / 2),
       0, 0, 0, 0, 'MANUAL',
       CONCAT('首次工作', IFNULL(q.fw, q.hire_date), '，折算区间', q.from_d, '~', q.to_d,
              '；折算', q.weighted / 365, '天，取整', FLOOR((q.weighted / 365) * 2) / 2, '天；2025前已休完，无结转'),
       0, q.org_code
FROM (
  SELECT ey.*, COALESCE(ey.first_work_date, ey.hire_date) fw,
         GREATEST(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'),
                  ey.hire_date,
                  DATE_ADD(COALESCE(ey.first_work_date, ey.hire_date), INTERVAL 1 YEAR)) from_d,
         LEAST(STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'),
               IFNULL(ey.resign_date, STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'))) to_d,
         (GREATEST(0, DATEDIFF(LEAST(
              LEAST(STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'), IFNULL(ey.resign_date, STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'))),
              DATE_ADD(COALESCE(ey.first_work_date, ey.hire_date), INTERVAL 10 YEAR)),
              GREATEST(GREATEST(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), ey.hire_date),
                       DATE_ADD(COALESCE(ey.first_work_date, ey.hire_date), INTERVAL 1 YEAR))
            ) + 1) * 5
          + GREATEST(0, DATEDIFF(LEAST(
              LEAST(STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'), IFNULL(ey.resign_date, STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'))),
              DATE_ADD(COALESCE(ey.first_work_date, ey.hire_date), INTERVAL 20 YEAR)),
              GREATEST(GREATEST(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), ey.hire_date),
                       DATE_ADD(COALESCE(ey.first_work_date, ey.hire_date), INTERVAL 10 YEAR))
            ) + 1) * 10
          + GREATEST(0, DATEDIFF(
              LEAST(STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'), IFNULL(ey.resign_date, STR_TO_DATE(CONCAT(ey.y, '-12-31'), '%Y-%m-%d'))),
              GREATEST(GREATEST(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), ey.hire_date),
                       DATE_ADD(COALESCE(ey.first_work_date, ey.hire_date), INTERVAL 20 YEAR))
            ) + 1) * 15) weighted
  FROM tmp128_emp_year ey
) q
WHERE q.from_d <= q.to_d
  AND FLOOR((q.weighted / 365) * 2) / 2 > 0;

INSERT INTO tmp128_quota
  (employee_id, leave_type, year, period_start, period_end, period_no, total_days, used_days,
   frozen_days, carryover_in, carryover_out, carryover_used, source, calc_detail, version, org_code)
SELECT ot.employee_id, 'COMPENSATORY', ot.y, STR_TO_DATE(CONCAT(ot.y, '-01-01'), '%Y-%m-%d'),
       STR_TO_DATE(CONCAT(ot.y, '-12-31'), '%Y-%m-%d'), 1,
       ot.total_days,
       GREATEST(0, ot.total_days - LEAST(10, MOD(ot.employee_id + ot.y * 17, 11))),
       0, 0, 0, 0, 'MANUAL', '加班结算自动创建（造数），1小时=1小时调休，8小时=1天',
       0, ot.org_code
FROM (
  SELECT o.employee_id, YEAR(o.work_date) y, MAX(o.org_code) org_code,
         ROUND(SUM(o.effective_hours) / 8, 2) total_days
  FROM tmp128_overtime o
  GROUP BY o.employee_id, YEAR(o.work_date)
) ot
WHERE ot.total_days > 0;

-- ---------------------------------------------------------------------------
-- 6. 请假记录（年假休完；调休对冲；事假/婚假/产假/陪产假）
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_leave;
CREATE TEMPORARY TABLE tmp128_leave (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  applicant_name VARCHAR(64) NOT NULL,
  leave_type VARCHAR(16) NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  start_period CHAR(2) NOT NULL,
  end_period CHAR(2) NOT NULL,
  start_time CHAR(5) DEFAULT NULL,
  end_time CHAR(5) DEFAULT NULL,
  day_mode VARCHAR(16) NOT NULL,
  days DECIMAL(6,2) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  status TINYINT NOT NULL,
  return_date DATE DEFAULT NULL,
  delegate_account_id BIGINT DEFAULT NULL,
  delegate_name VARCHAR(64) DEFAULT NULL,
  approver_account_id BIGINT DEFAULT NULL,
  approver_name VARCHAR(64) DEFAULT NULL,
  approve_note VARCHAR(255) DEFAULT NULL,
  approved_at DATETIME DEFAULT NULL,
  approval_instance_id BIGINT DEFAULT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  leave_no VARCHAR(32) DEFAULT NULL,
  KEY idx_leave_emp_year (employee_id, start_date),
  KEY idx_leave_type (leave_type, status)
) ENGINE=InnoDB;
ALTER TABLE tmp128_leave AUTO_INCREMENT = 4500000000000000001;

-- 6.1 年假：2022-2025 按额度全部休完，2026 使用 60%
INSERT INTO tmp128_leave
  (employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
   start_time, end_time, day_mode, days, reason, status, return_date, approver_account_id, approver_name,
   approve_note, approved_at, org_code)
SELECT q.employee_id, ey.account_id, ey.name, 'ANNUAL',
       DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'),
                INTERVAL (180 + MOD(q.employee_id, 60)) DAY),
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'),
                INTERVAL (180 + MOD(q.employee_id, 60)) DAY), INTERVAL (q.used_days - 1) DAY),
       'AM','PM','09:00','18:00','NATURAL', q.used_days, '年假休整', 1,
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'),
                INTERVAL (180 + MOD(q.employee_id, 60)) DAY), INTERVAL (q.used_days + 1) DAY),
       @hr_account_id, '王浩然', '审批通过', DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'), INTERVAL 200 DAY), q.org_code
FROM tmp128_quota q
JOIN tmp128_emp_year ey ON ey.employee_id = q.employee_id AND ey.y = q.year
WHERE q.leave_type = 'ANNUAL' AND q.used_days > 0;

-- 6.2 调休：按额度消耗，剩余<=10天；单次最多10天，超出拆单
DROP TEMPORARY TABLE IF EXISTS tmp128_chunk;
CREATE TEMPORARY TABLE tmp128_chunk (n TINYINT NOT NULL PRIMARY KEY) ENGINE=MEMORY;
INSERT INTO tmp128_chunk (n) VALUES (1),(2),(3),(4);

INSERT INTO tmp128_leave
  (employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
   start_time, end_time, day_mode, days, reason, status, return_date, approver_account_id, approver_name,
   approve_note, approved_at, org_code)
SELECT q.employee_id, ey.account_id, ey.name, 'COMPENSATORY',
       DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'),
                INTERVAL (60 + MOD(q.employee_id, 90) + (c.n - 1) * 15) DAY),
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'),
                INTERVAL (60 + MOD(q.employee_id, 90) + (c.n - 1) * 15) DAY),
                INTERVAL (LEAST(10, q.used_days - (c.n - 1) * 10) - 1) DAY),
       'AM','PM','09:00','18:00','NATURAL',
       LEAST(10, q.used_days - (c.n - 1) * 10), '加班调休', 1,
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'),
                INTERVAL (60 + MOD(q.employee_id, 90) + (c.n - 1) * 15) DAY),
                INTERVAL (LEAST(10, q.used_days - (c.n - 1) * 10) + 1) DAY),
       @hr_account_id, '王浩然', '审批通过', DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'), INTERVAL 80 DAY), q.org_code
FROM tmp128_quota q
JOIN tmp128_emp_year ey ON ey.employee_id = q.employee_id AND ey.y = q.year
JOIN tmp128_chunk c ON (c.n - 1) * 10 < q.used_days
WHERE q.leave_type = 'COMPENSATORY' AND q.used_days > 0;

-- 6.3 事假
INSERT INTO tmp128_leave
  (employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
   start_time, end_time, day_mode, days, reason, status, return_date, approver_account_id, approver_name,
   approve_note, approved_at, org_code)
SELECT ey.employee_id, ey.account_id, ey.name, 'PERSONAL',
       DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (30 + MOD(ey.employee_id + ey.y, 180)) DAY),
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (30 + MOD(ey.employee_id + ey.y, 180)) DAY),
                INTERVAL (MOD(ey.rn + ey.y, 3)) DAY),
       'AM','PM','09:00','18:00','NATURAL', (1 + MOD(ey.rn + ey.y, 3)), '个人事务', 1,
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (30 + MOD(ey.employee_id + ey.y, 180)) DAY),
                INTERVAL (MOD(ey.rn + ey.y, 3) + 2) DAY),
       @hr_account_id, '王浩然', '审批通过', DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL 35 DAY), ey.org_code
FROM tmp128_emp_year ey
WHERE MOD(ey.rn + ey.y * 7, 9) = 0;

-- 6.4 婚假
INSERT INTO tmp128_leave
  (employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
   start_time, end_time, day_mode, days, reason, status, return_date, approver_account_id, approver_name,
   approve_note, approved_at, org_code)
SELECT ey.employee_id, ey.account_id, ey.name, 'MARRIAGE',
       DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (45 + MOD(ey.employee_id + ey.y * 3, 160)) DAY),
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (45 + MOD(ey.employee_id + ey.y * 3, 160)) DAY),
                INTERVAL (2 + MOD(ey.rn + ey.y, 5)) DAY),
       'AM','PM','09:00','18:00','NATURAL', (3 + MOD(ey.rn + ey.y, 5)), '婚假', 1,
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (45 + MOD(ey.employee_id + ey.y * 3, 160)) DAY),
                INTERVAL (5 + MOD(ey.rn + ey.y, 5)) DAY),
       @hr_account_id, '王浩然', '审批通过', DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL 50 DAY), ey.org_code
FROM tmp128_emp_year ey
WHERE MOD(ey.rn + ey.y * 11, 19) = 0
  AND ey.birthday IS NOT NULL
  AND TIMESTAMPDIFF(YEAR, ey.birthday, STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d')) >= 22;

-- 6.5 产假（女性）
INSERT INTO tmp128_leave
  (employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
   start_time, end_time, day_mode, days, reason, status, return_date, approver_account_id, approver_name,
   approve_note, approved_at, org_code)
SELECT ey.employee_id, ey.account_id, ey.name, 'MATERNITY',
       DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (20 + MOD(ey.employee_id + ey.y * 5, 100)) DAY),
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (20 + MOD(ey.employee_id + ey.y * 5, 100)) DAY),
                INTERVAL (29 + MOD(ey.rn + ey.y, 20)) DAY),
       'AM','PM','09:00','18:00','NATURAL', (30 + MOD(ey.rn + ey.y, 20)), '产假', 1,
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (20 + MOD(ey.employee_id + ey.y * 5, 100)) DAY),
                INTERVAL (32 + MOD(ey.rn + ey.y, 20)) DAY),
       @hr_account_id, '王浩然', '审批通过', DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL 25 DAY), ey.org_code
FROM tmp128_emp_year ey
WHERE ey.gender = 2
  AND MOD(ey.rn + ey.y * 13, 15) = 0
  AND ey.birthday IS NOT NULL
  AND TIMESTAMPDIFF(YEAR, ey.birthday, STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d')) BETWEEN 22 AND 40;

-- 6.6 陪产假（男性）
INSERT INTO tmp128_leave
  (employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
   start_time, end_time, day_mode, days, reason, status, return_date, approver_account_id, approver_name,
   approve_note, approved_at, org_code)
SELECT ey.employee_id, ey.account_id, ey.name, 'PATERNITY',
       DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (25 + MOD(ey.employee_id + ey.y * 7, 170)) DAY),
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (25 + MOD(ey.employee_id + ey.y * 7, 170)) DAY),
                INTERVAL (2 + MOD(ey.rn + ey.y, 13)) DAY),
       'AM','PM','09:00','18:00','NATURAL', (3 + MOD(ey.rn + ey.y, 13)), '陪产假', 1,
       DATE_ADD(DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL (25 + MOD(ey.employee_id + ey.y * 7, 170)) DAY),
                INTERVAL (5 + MOD(ey.rn + ey.y, 13)) DAY),
       @hr_account_id, '王浩然', '审批通过', DATE_ADD(STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d'), INTERVAL 30 DAY), ey.org_code
FROM tmp128_emp_year ey
WHERE ey.gender = 1
  AND MOD(ey.rn + ey.y * 17, 21) = 0
  AND ey.birthday IS NOT NULL
  AND TIMESTAMPDIFF(YEAR, ey.birthday, STR_TO_DATE(CONCAT(ey.y, '-01-01'), '%Y-%m-%d')) BETWEEN 22 AND 45;

UPDATE tmp128_leave
SET leave_no = CONCAT('LV-', DATE_FORMAT(start_date, '%Y'), '-', LPAD(CAST(id AS CHAR), 19, '0')),
    return_date = LEAST(return_date, '2026-10-31');

DROP TEMPORARY TABLE IF EXISTS tmp128_leave_day;
CREATE TEMPORARY TABLE tmp128_leave_day (
  employee_id BIGINT NOT NULL,
  d DATE NOT NULL,
  leave_id BIGINT NOT NULL,
  leave_type VARCHAR(16) NOT NULL,
  PRIMARY KEY (employee_id, d),
  KEY idx_ld_emp (employee_id, d)
) ENGINE=InnoDB;
INSERT IGNORE INTO tmp128_leave_day (employee_id, d, leave_id, leave_type)
SELECT l.employee_id, DATE_ADD(l.start_date, INTERVAL s.n DAY), l.id, l.leave_type
FROM tmp128_leave l
JOIN tmp128_seq s ON DATE_ADD(l.start_date, INTERVAL s.n DAY) <= l.end_date;

-- ---------------------------------------------------------------------------
-- 7. 审批实例 / 任务 / 流水（加班与请假全部已通过）
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_inst;
CREATE TEMPORARY TABLE tmp128_inst (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  template_id BIGINT NOT NULL,
  template_code VARCHAR(64) NOT NULL,
  biz_type VARCHAR(64) NOT NULL,
  biz_name VARCHAR(64) NOT NULL,
  biz_id VARCHAR(64) NOT NULL,
  subject_id VARCHAR(64) NOT NULL,
  biz_id_kind VARCHAR(16) NOT NULL,
  biz_no VARCHAR(64) NOT NULL,
  appr_no VARCHAR(64) NOT NULL,
  title VARCHAR(200) NOT NULL,
  applicant_id BIGINT NOT NULL,
  applicant_name VARCHAR(64) NOT NULL,
  applicant_org_id BIGINT DEFAULT NULL,
  org_path VARCHAR(255) NOT NULL,
  form_data MEDIUMTEXT NOT NULL,
  snapshot MEDIUMTEXT NOT NULL,
  table_bindings MEDIUMTEXT NOT NULL,
  status TINYINT NOT NULL,
  current_step INT NOT NULL,
  total_step INT NOT NULL,
  callback_status TINYINT NOT NULL,
  callback_url VARCHAR(255) NOT NULL,
  finished_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL,
  biz_num BIGINT DEFAULT NULL,
  KEY idx_inst_biz (biz_type, biz_id),
  KEY idx_inst_biznum (biz_num)
) ENGINE=InnoDB;
ALTER TABLE tmp128_inst AUTO_INCREMENT = 9210000000000000001;

SET @snap_ot_1 = '{"version":1,"steps":[{"seq":1,"name":"直属主管审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":9233,"seq":1,"name":"直属主管","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER","levelOffset":0,"toRoot":false}]}]}]}';
SET @snap_ot_2 = '{"version":1,"steps":[{"seq":1,"name":"直属主管审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":9234,"seq":1,"name":"直属主管","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER","levelOffset":0,"toRoot":false}]}]},{"seq":2,"name":"人力资源中心终审","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":9235,"seq":2,"name":"人力资源中心负责人","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]}]}]}';
SET @snap_leave = '{"version":2,"steps":[{"seq":1,"name":"直属主管审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":2118399454165803010,"seq":1,"name":"部门负责人","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER","levelOffset":0,"source":"FIELD:employeeId:USER","toRoot":false}]}]},{"seq":2,"name":"人力资源中心审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":2118399454165803011,"seq":1,"name":"","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]}]}]}';
SET @bind_ot = '{"appCode":"ehr","subjectKey":"employeeId","tables":[{"table":"ehr_employee","label":"员工档案","main":true,"mode":"MAIN_ROW"},{"table":"ehr_overtime","fk":"employee_id","label":"加班申请","main":false,"mode":"BIZ_ROW"}]}';
SET @bind_leave = '{"appCode":"ehr","subjectKey":"employeeId","tables":[{"table":"ehr_employee","label":"员工档案","main":true,"mode":"MAIN_ROW"},{"table":"ehr_leave","fk":"employee_id","label":"请假申请","main":false,"mode":"BIZ_ROW"}]}';

INSERT INTO tmp128_inst
  (template_id, template_code, biz_type, biz_name, biz_id, subject_id, biz_id_kind, biz_no, appr_no, title,
   applicant_id, applicant_name, applicant_org_id, org_path, form_data, snapshot, table_bindings,
   status, current_step, total_step, callback_status, callback_url, finished_at, created_at, biz_num)
SELECT IF(o.cum_hours > 8, 9015, 9014),
       IF(o.cum_hours > 8, 'ehr_overtime_hr_default', 'ehr_overtime_default'),
       IF(o.cum_hours > 8, 'ehr.overtime.hr', 'ehr.overtime'), '加班',
       CAST(o.id AS CHAR), CAST(o.employee_id AS CHAR), 'DOC', o.overtime_no, '',
       CONCAT('加班审批 · ', e.name, ' · ', o.work_date),
       o.account_id, e.name, e.org_id, IFNULL(e.org_code, ''),
       JSON_OBJECT('employeeId', CAST(o.employee_id AS CHAR), 'empNo', e.emp_no, 'name', e.name,
                   'workDate', DATE_FORMAT(o.work_date, '%Y-%m-%d'), 'hours', o.hours,
                   'type', o.type, 'typeName', IF(o.type = 'RESTDAY', '休息日加班', '工作日加班'),
                   'monthlyHours', o.cum_hours, 'reason', o.reason, 'submitter', e.name),
       IF(o.cum_hours > 8, @snap_ot_2, @snap_ot_1), @bind_ot,
       1, IF(o.cum_hours > 8, 2, 1), IF(o.cum_hours > 8, 2, 1), 2,
       'http://10.2.0.7:9080/internal/ehr/approval-callback',
       DATE_ADD(o.work_date, INTERVAL 2 DAY), DATE_ADD(o.work_date, INTERVAL 1 DAY), o.id
FROM tmp128_overtime o
JOIN ehr.ehr_employee e ON e.id = o.employee_id
ORDER BY o.work_date, o.id;

INSERT INTO tmp128_inst
  (template_id, template_code, biz_type, biz_name, biz_id, subject_id, biz_id_kind, biz_no, appr_no, title,
   applicant_id, applicant_name, applicant_org_id, org_path, form_data, snapshot, table_bindings,
   status, current_step, total_step, callback_status, callback_url, finished_at, created_at, biz_num)
SELECT 9003, 'ehr_leave_default', 'ehr.leave', '请假审批',
       CAST(l.id AS CHAR), CAST(l.employee_id AS CHAR), 'DOC', l.leave_no, '',
       CONCAT('请假审批 · ', l.applicant_name, ' · ',
              CASE l.leave_type WHEN 'ANNUAL' THEN '年假' WHEN 'COMPENSATORY' THEN '调休'
                   WHEN 'PERSONAL' THEN '事假' WHEN 'MARRIAGE' THEN '婚假'
                   WHEN 'MATERNITY' THEN '产假' WHEN 'PATERNITY' THEN '陪产假' ELSE '其他' END),
       l.account_id, l.applicant_name, e.org_id, IFNULL(e.org_code, ''),
       JSON_OBJECT('employeeId', CAST(l.employee_id AS CHAR), 'empNo', e.emp_no, 'name', l.applicant_name,
                   'orgPath', IFNULL(e.org_code, ''), 'leaveType', l.leave_type,
                   'leaveTypeName', CASE l.leave_type WHEN 'ANNUAL' THEN '年假' WHEN 'COMPENSATORY' THEN '调休'
                        WHEN 'PERSONAL' THEN '事假' WHEN 'MARRIAGE' THEN '婚假'
                        WHEN 'MATERNITY' THEN '产假' WHEN 'PATERNITY' THEN '陪产假' ELSE '其他' END,
                   'days', l.days, 'startDate', DATE_FORMAT(l.start_date, '%Y-%m-%d'),
                   'endDate', DATE_FORMAT(l.end_date, '%Y-%m-%d'), 'startTime', l.start_time,
                   'endTime', l.end_time, 'reason', l.reason, 'delegateName', IFNULL(l.delegate_name, ''),
                   'submitter', l.applicant_name),
       @snap_leave, @bind_leave,
       1, 2, 2, 2, 'http://10.2.0.7:9080/internal/ehr/approval-callback',
       DATE_ADD(l.start_date, INTERVAL 2 DAY), DATE_ADD(l.start_date, INTERVAL 1 DAY), l.id
FROM tmp128_leave l
JOIN ehr.ehr_employee e ON e.id = l.employee_id
ORDER BY l.start_date, l.id;

-- 审批单号按后端规则生成规范格式 SP-YYYYMMDD-6位流水（MySQL 5.7 用会话变量递增，不用雪花ID当流水）
SET @rn128 = 900000;
UPDATE tmp128_inst i
JOIN (
  SELECT x.id,
         CONCAT('SP-', DATE_FORMAT(x.created_at, '%Y%m%d'), '-', LPAD(@rn128 := @rn128 + 1, 6, '0')) AS new_no
  FROM (SELECT id, created_at FROM tmp128_inst ORDER BY created_at, id) x
) m ON i.id = m.id
SET i.appr_no = m.new_no;
UPDATE tmp128_overtime o JOIN tmp128_inst i ON i.biz_num = o.id SET o.inst_id = i.id;
UPDATE tmp128_leave l JOIN tmp128_inst i ON i.biz_num = l.id SET l.approval_instance_id = i.id;

DROP TEMPORARY TABLE IF EXISTS tmp128_task;
CREATE TEMPORARY TABLE tmp128_task (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  instance_id BIGINT NOT NULL,
  step_seq INT NOT NULL,
  step_name VARCHAR(64) NOT NULL,
  node_id BIGINT NOT NULL,
  node_seq INT NOT NULL,
  node_name VARCHAR(64) NOT NULL,
  approver_id BIGINT NOT NULL,
  approver_name VARCHAR(64) NOT NULL,
  approver_source VARCHAR(16) NOT NULL,
  delegate_owner_id BIGINT DEFAULT NULL,
  delegate_owner_name VARCHAR(64) DEFAULT NULL,
  task_kind VARCHAR(8) NOT NULL,
  status TINYINT NOT NULL,
  approve_mode VARCHAR(8) NOT NULL,
  seq_in_node INT NOT NULL,
  opinion VARCHAR(500) NOT NULL,
  acted_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL,
  branch_path VARCHAR(256) NOT NULL,
  depth INT NOT NULL,
  KEY idx_task_inst (instance_id, step_seq)
) ENGINE=InnoDB;
ALTER TABLE tmp128_task AUTO_INCREMENT = 9215000000000000001;

INSERT INTO tmp128_task
  (instance_id, step_seq, step_name, node_id, node_seq, node_name, approver_id, approver_name,
   approver_source, delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode, seq_in_node,
   opinion, acted_at, created_at, branch_path, depth)
SELECT i.id, s.step_seq, s.step_name, s.node_id, s.step_seq, s.node_name,
       @hr_account_id, '王浩然', 'USER', @hr_account_id, '王浩然', 'APPROVE', 1, 'ANY', 0,
       '审批通过', DATE_ADD(i.finished_at, INTERVAL (s.step_seq - 24) HOUR), i.created_at, '', 0
FROM tmp128_inst i
JOIN (
  SELECT 1 step_seq, '直属主管审批' step_name, 9233 node_id, '直属主管' node_name
  UNION ALL SELECT 2, '人力资源中心终审', 9235, '人力资源中心负责人'
) s ON s.step_seq <= i.total_step
WHERE i.biz_type IN ('ehr.overtime','ehr.overtime.hr')
  AND i.total_step = 2;

INSERT INTO tmp128_task
  (instance_id, step_seq, step_name, node_id, node_seq, node_name, approver_id, approver_name,
   approver_source, delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode, seq_in_node,
   opinion, acted_at, created_at, branch_path, depth)
SELECT i.id, 1, '直属主管审批', 9233, 1, '直属主管',
       @hr_account_id, '王浩然', 'USER', @hr_account_id, '王浩然', 'APPROVE', 1, 'ANY', 0,
       '审批通过', DATE_ADD(i.finished_at, INTERVAL -1 DAY), i.created_at, '', 0
FROM tmp128_inst i
WHERE i.biz_type = 'ehr.overtime' AND i.total_step = 1;

INSERT INTO tmp128_task
  (instance_id, step_seq, step_name, node_id, node_seq, node_name, approver_id, approver_name,
   approver_source, delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode, seq_in_node,
   opinion, acted_at, created_at, branch_path, depth)
SELECT i.id, s.step_seq, s.step_name, s.node_id, s.step_seq, s.node_name,
       @hr_account_id, '王浩然', 'USER', @hr_account_id, '王浩然', 'APPROVE', 1, 'ANY', 0,
       '审批通过', DATE_ADD(i.finished_at, INTERVAL (s.step_seq - 24) HOUR), i.created_at, '', 0
FROM tmp128_inst i
JOIN (
  SELECT 1 step_seq, '直属主管审批' step_name, 2118399454165803010 node_id, '部门负责人' node_name
  UNION ALL SELECT 2, '人力资源中心审批', 2118399454165803011, '人力资源中心审批'
) s ON s.step_seq <= i.total_step
WHERE i.biz_type = 'ehr.leave';

DROP TEMPORARY TABLE IF EXISTS tmp128_act;
CREATE TEMPORARY TABLE tmp128_act (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  instance_id BIGINT NOT NULL,
  task_id BIGINT DEFAULT NULL,
  step_seq INT NOT NULL,
  node_id BIGINT DEFAULT NULL,
  node_name VARCHAR(64) NOT NULL,
  actor_id BIGINT NOT NULL,
  actor_name VARCHAR(64) NOT NULL,
  action VARCHAR(16) NOT NULL,
  opinion VARCHAR(500) NOT NULL,
  created_at DATETIME NOT NULL,
  KEY idx_act_inst (instance_id, created_at)
) ENGINE=InnoDB;
ALTER TABLE tmp128_act AUTO_INCREMENT = 9220000000000000001;

INSERT INTO tmp128_act (instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name, action, opinion, created_at)
SELECT i.id, NULL, 0, NULL, '', i.applicant_id, i.applicant_name, 'SUBMIT', '提交申请', i.created_at
FROM tmp128_inst i;

INSERT INTO tmp128_act (instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name, action, opinion, created_at)
SELECT t.instance_id, t.id, t.step_seq, t.node_id, t.node_name, t.approver_id, t.approver_name, 'APPROVE', t.opinion, t.acted_at
FROM tmp128_task t;

-- ---------------------------------------------------------------------------
-- 8. 额度流水（每个额度一条 DEDUCT，全部审批通过）
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_qlog;
CREATE TEMPORARY TABLE tmp128_qlog (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  quota_id BIGINT NOT NULL,
  employee_id BIGINT NOT NULL,
  leave_id BIGINT DEFAULT NULL,
  biz_key VARCHAR(96) NOT NULL,
  action VARCHAR(16) NOT NULL,
  days DECIMAL(6,2) NOT NULL,
  before_available DECIMAL(6,2) NOT NULL,
  after_available DECIMAL(6,2) NOT NULL,
  operator_id BIGINT DEFAULT NULL,
  remark VARCHAR(255) NOT NULL,
  created_at DATETIME NOT NULL,
  org_code VARCHAR(32) DEFAULT NULL
) ENGINE=InnoDB;
ALTER TABLE tmp128_qlog AUTO_INCREMENT = 4700000000000000001;

INSERT INTO tmp128_qlog
  (quota_id, employee_id, leave_id, biz_key, action, days, before_available, after_available,
   operator_id, remark, created_at, org_code)
SELECT q.id, q.employee_id, lm.leave_id, CONCAT('LEAVE:', lm.leave_id, ':DEDUCT'), 'DEDUCT',
       q.used_days, q.total_days, q.total_days - q.used_days,
       @hr_account_id, '造数：审批通过直接扣减额度', DATE_ADD(STR_TO_DATE(CONCAT(q.year, '-01-01'), '%Y-%m-%d'), INTERVAL 100 DAY), q.org_code
FROM tmp128_quota q
JOIN (
  SELECT employee_id, leave_type, YEAR(start_date) y, MIN(id) leave_id
  FROM tmp128_leave
  WHERE leave_type IN ('ANNUAL','COMPENSATORY')
  GROUP BY employee_id, leave_type, YEAR(start_date)
) lm ON lm.employee_id = q.employee_id AND lm.leave_type = q.leave_type AND lm.y = q.year
WHERE q.used_days > 0;

-- ---------------------------------------------------------------------------
-- 9. 考勤日结果 / 打卡 / 补卡 / 月汇总
-- ---------------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp128_daily;
CREATE TEMPORARY TABLE tmp128_daily (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  work_date DATE NOT NULL,
  rule_id BIGINT DEFAULT NULL,
  rule_snapshot TEXT,
  shift_start TIME NOT NULL,
  shift_end TIME NOT NULL,
  first_in DATETIME DEFAULT NULL,
  last_out DATETIME DEFAULT NULL,
  in_time DATETIME DEFAULT NULL,
  out_time DATETIME DEFAULT NULL,
  late_minutes INT NOT NULL,
  early_minutes INT NOT NULL,
  absent_minutes INT NOT NULL,
  absent_hours DECIMAL(5,2) NOT NULL,
  work_minutes INT NOT NULL,
  overtime_minutes INT NOT NULL,
  day_type VARCHAR(16) NOT NULL,
  status VARCHAR(24) NOT NULL,
  leave_id BIGINT DEFAULT NULL,
  leave_type VARCHAR(16) DEFAULT NULL,
  correction_status TINYINT NOT NULL,
  remark VARCHAR(255) NOT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  is_missing TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  KEY idx_daily_emp_date (employee_id, work_date),
  KEY idx_daily_month (work_date)
) ENGINE=InnoDB;
ALTER TABLE tmp128_daily AUTO_INCREMENT = 4000000000000000001;

INSERT INTO tmp128_daily
  (employee_id, work_date, rule_id, rule_snapshot, shift_start, shift_end, first_in, last_out,
   in_time, out_time, late_minutes, early_minutes, absent_minutes, absent_hours, work_minutes,
   overtime_minutes, day_type, status, leave_id, leave_type, correction_status, remark, org_code,
   is_missing, created_at)
SELECT x.employee_id, x.d, 3751999000000000001,
       '{"code":"DEFAULT","workStart":"09:00","workEnd":"18:00","lateGrace":0,"earlyGrace":0}',
       '09:00:00','18:00:00',
       x.first_in, x.last_out, x.in_time, x.out_time,
       x.late_minutes, x.early_minutes, 0, 0.00, 0, x.overtime_minutes,
       x.day_type, x.status, x.leave_id, x.leave_type, 0,
       CASE WHEN x.leave_id IS NOT NULL THEN '已请假' WHEN x.is_missing = 1 THEN '缺下班卡已补卡' ELSE '' END,
       x.org_code, x.is_missing, DATE_ADD(x.d, INTERVAL 1 DAY)
FROM (
  SELECT ed.*, ld.leave_id, ld.leave_type,
         MOD(ed.rn + ed.day_seq * 19, ed.cnt) bucket,
         MOD(ed.rn + ed.week_seq * 23 + IF(DAYOFWEEK(ed.d) = 7, 10, 0), ed.cnt) weekend_bucket,
         ot.hours ot_hours,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN 0
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) < 5
                   THEN 5 + MOD(ed.rn * 7 + ed.day_seq * 11, 40) ELSE 0 END late_minutes,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN 0
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) < 5
                   THEN 5 + MOD(ed.rn * 11 + ed.day_seq * 7, 30) ELSE 0 END early_minutes,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN 0
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) BETWEEN 35 AND 950
                   AND MOD(ed.rn * 31 + ed.day_seq * 7, 97) = 0 THEN 1 ELSE 0 END is_missing,
         CASE WHEN ld.leave_id IS NOT NULL THEN 'LEAVE'
              WHEN ed.day_type = 'LEGAL_HOLIDAY' THEN 'HOLIDAY'
              WHEN ed.day_type = 'REST' THEN 'REST'
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) < 5
                   THEN CASE MOD(ed.rn + ed.day_seq * 3, 3)
                             WHEN 0 THEN 'LATE' WHEN 1 THEN 'EARLY' ELSE 'LATE_EARLY' END
              ELSE 'NORMAL' END status,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN NULL
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) < 5
                   THEN DATE_ADD(ed.d, INTERVAL (540 + 5 + MOD(ed.rn * 7 + ed.day_seq * 11, 40)) MINUTE)
              ELSE DATE_ADD(ed.d, INTERVAL (525 + MOD(ed.rn + ed.day_seq, 15)) MINUTE) END in_time,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN NULL
              WHEN ot.hours IS NOT NULL
                   THEN DATE_ADD(ed.d, INTERVAL (1110 + CAST(ot.hours * 60 AS UNSIGNED)) MINUTE)
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) < 5
                   THEN DATE_ADD(ed.d, INTERVAL (1080 - (5 + MOD(ed.rn * 11 + ed.day_seq * 7, 30))) MINUTE)
              ELSE DATE_ADD(ed.d, INTERVAL (1080 + MOD(ed.rn, 15)) MINUTE) END out_time,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN NULL
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) < 5
                   THEN DATE_ADD(ed.d, INTERVAL (540 + 5 + MOD(ed.rn * 7 + ed.day_seq * 11, 40)) MINUTE)
              ELSE DATE_ADD(ed.d, INTERVAL (525 + MOD(ed.rn + ed.day_seq, 15)) MINUTE) END first_in,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN NULL
              WHEN ot.hours IS NOT NULL
                   THEN DATE_ADD(ed.d, INTERVAL (1110 + CAST(ot.hours * 60 AS UNSIGNED)) MINUTE)
              WHEN MOD(ed.rn + ed.day_seq * 19, ed.cnt) < 5
                   THEN DATE_ADD(ed.d, INTERVAL (1080 - (5 + MOD(ed.rn * 11 + ed.day_seq * 7, 30))) MINUTE)
              ELSE DATE_ADD(ed.d, INTERVAL (1080 + MOD(ed.rn, 15)) MINUTE) END last_out,
         CASE WHEN ld.leave_id IS NOT NULL OR ed.day_type <> 'WORKDAY' THEN 0
              ELSE IFNULL(ot.hours, 0) * 60 END overtime_minutes
  FROM tmp128_emp_day ed
  LEFT JOIN tmp128_leave_day ld ON ld.employee_id = ed.employee_id AND ld.d = ed.d
  LEFT JOIN tmp128_overtime ot ON ot.employee_id = ed.employee_id AND ot.work_date = ed.d
) x;

-- 修正 work_minutes：上面先占位，这里按状态统一重算
UPDATE tmp128_daily
SET work_minutes = CASE
  WHEN day_type <> 'WORKDAY' OR status = 'LEAVE' THEN 0
  ELSE 480 - late_minutes - early_minutes + overtime_minutes END;

DROP TEMPORARY TABLE IF EXISTS tmp128_punch;
CREATE TEMPORARY TABLE tmp128_punch (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  punch_time DATETIME NOT NULL,
  punch_type VARCHAR(8) DEFAULT NULL,
  source VARCHAR(16) NOT NULL,
  device_no VARCHAR(64) NOT NULL,
  location VARCHAR(128) NOT NULL,
  remark VARCHAR(255) NOT NULL,
  created_at DATETIME NOT NULL,
  KEY idx_punch_emp_time (employee_id, punch_time)
) ENGINE=InnoDB;
ALTER TABLE tmp128_punch AUTO_INCREMENT = 4100000000000000001;

INSERT INTO tmp128_punch (employee_id, punch_time, punch_type, source, device_no, location, remark, created_at)
SELECT employee_id, in_time, 'IN', 'MOCK', 'MOCK-01', '考勤机', '', DATE_ADD(work_date, INTERVAL 1 DAY)
FROM tmp128_daily WHERE in_time IS NOT NULL;

INSERT INTO tmp128_punch (employee_id, punch_time, punch_type, source, device_no, location, remark, created_at)
SELECT employee_id, out_time, 'OUT', 'MOCK', 'MOCK-01', '考勤机', '', DATE_ADD(work_date, INTERVAL 1 DAY)
FROM tmp128_daily WHERE out_time IS NOT NULL AND is_missing = 0;

DROP TEMPORARY TABLE IF EXISTS tmp128_correction;
CREATE TEMPORARY TABLE tmp128_correction (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  work_date DATE NOT NULL,
  type VARCHAR(16) NOT NULL,
  punch_type VARCHAR(8) NOT NULL,
  punch_time DATETIME NOT NULL,
  overtime_id BIGINT DEFAULT NULL,
  hours DECIMAL(5,2) DEFAULT NULL,
  reason VARCHAR(255) NOT NULL,
  status TINYINT NOT NULL,
  approval_instance_id BIGINT DEFAULT NULL,
  applicant_account_id BIGINT DEFAULT NULL,
  applicant_name VARCHAR(64) NOT NULL,
  approve_note VARCHAR(255) NOT NULL,
  approved_at DATETIME NOT NULL,
  correction_no VARCHAR(32) DEFAULT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  KEY idx_corr_emp_date (employee_id, work_date)
) ENGINE=InnoDB;
ALTER TABLE tmp128_correction AUTO_INCREMENT = 4400000000000000001;

INSERT INTO tmp128_correction
  (employee_id, work_date, type, punch_type, punch_time, hours, reason, status,
   applicant_account_id, applicant_name, approve_note, approved_at, org_code)
SELECT d.employee_id, d.work_date, 'MISSING_PUNCH', 'OUT', d.out_time, NULL, '下班卡漏打卡，补卡申请', 1,
       e.account_id, e.name, '补卡通过', DATE_ADD(d.work_date, INTERVAL 2 DAY), d.org_code
FROM tmp128_daily d
JOIN ehr.ehr_employee e ON e.id = d.employee_id
WHERE d.is_missing = 1 AND d.out_time IS NOT NULL;

UPDATE tmp128_correction
SET correction_no = CONCAT('COR-', DATE_FORMAT(work_date, '%Y'), '-', LPAD(CAST(id AS CHAR), 19, '0'));

UPDATE tmp128_daily d
JOIN tmp128_correction c ON c.employee_id = d.employee_id AND c.work_date = d.work_date
SET d.correction_status = 2;

DROP TEMPORARY TABLE IF EXISTS tmp128_month;
CREATE TEMPORARY TABLE tmp128_month (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  month CHAR(7) NOT NULL,
  should_days DECIMAL(6,2) NOT NULL,
  actual_days DECIMAL(6,2) NOT NULL,
  leave_days DECIMAL(6,2) NOT NULL,
  overtime_hours DECIMAL(6,2) NOT NULL,
  absent_days DECIMAL(6,2) NOT NULL,
  late_minutes INT NOT NULL,
  early_minutes INT NOT NULL,
  absent_hours DECIMAL(6,2) NOT NULL,
  work_hours DECIMAL(7,2) NOT NULL,
  confirmed TINYINT NOT NULL,
  org_code VARCHAR(32) DEFAULT NULL,
  UNIQUE KEY uk_tmp_month (employee_id, month)
) ENGINE=InnoDB;
ALTER TABLE tmp128_month AUTO_INCREMENT = 4200000000000000001;

INSERT INTO tmp128_month
  (employee_id, month, should_days, actual_days, leave_days, overtime_hours, absent_days,
   late_minutes, early_minutes, absent_hours, work_hours, confirmed, org_code)
SELECT d.employee_id, DATE_FORMAT(d.work_date, '%Y-%m') ym,
       SUM(CASE WHEN d.day_type = 'WORKDAY' THEN 1 ELSE 0 END),
       SUM(CASE WHEN d.day_type = 'WORKDAY' AND d.status <> 'LEAVE' AND d.first_in IS NOT NULL THEN 1 ELSE 0 END),
       SUM(CASE WHEN d.status = 'LEAVE' THEN 1 ELSE 0 END),
       IFNULL(MAX(oh.hours), 0), 0,
       SUM(d.late_minutes), SUM(d.early_minutes), 0,
       ROUND(SUM(d.work_minutes) / 60, 2), 1, MAX(d.org_code)
FROM tmp128_daily d
LEFT JOIN (
  SELECT employee_id, DATE_FORMAT(work_date, '%Y-%m') ym, SUM(hours) hours
  FROM tmp128_overtime GROUP BY employee_id, DATE_FORMAT(work_date, '%Y-%m')
) oh ON oh.employee_id = d.employee_id AND oh.ym = DATE_FORMAT(d.work_date, '%Y-%m')
GROUP BY d.employee_id, DATE_FORMAT(d.work_date, '%Y-%m');

-- ---------------------------------------------------------------------------
-- 10. 写回生产表
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO ehr.ehr_work_calendar (work_date, is_workday, holiday_name)
SELECT d, is_workday, holiday_name FROM tmp128_cal;

INSERT INTO ehr.ehr_overtime
  (id, employee_id, account_id, work_date, start_time, end_time, hours, type, reason, status,
   settle_status, effective_hours, settled_at, calc_detail, approve_note, created_at, overtime_no, org_code)
SELECT id, employee_id, account_id, work_date, start_time, end_time, hours, type, reason, status,
       settle_status, effective_hours, settled_at, calc_detail, approve_note, created_at, overtime_no, org_code
FROM tmp128_overtime;

INSERT INTO ehr.ehr_leave_quota
  (id, employee_id, leave_type, year, period_start, period_end, period_no, total_days, used_days,
   frozen_days, carryover_in, carryover_out, carryover_used, carryover_expire_at, source, calc_detail,
   version, org_code)
SELECT id, employee_id, leave_type, year, period_start, period_end, period_no, total_days, used_days,
       frozen_days, carryover_in, carryover_out, carryover_used, NULL, source, calc_detail, version, org_code
FROM tmp128_quota;

INSERT INTO ehr.ehr_leave
  (id, employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
   start_time, end_time, day_mode, days, reason, status, return_date, delegate_account_id, delegate_name,
   approver_account_id, approver_name, approve_note, approved_at, deleted, created_at, updated_at,
   approval_instance_id, attachment_id, leave_no, org_code)
SELECT id, employee_id, account_id, applicant_name, leave_type, start_date, end_date, start_period, end_period,
       start_time, end_time, day_mode, days, reason, status, return_date, delegate_account_id, delegate_name,
       approver_account_id, approver_name, approve_note, approved_at, 0, approved_at, approved_at,
       approval_instance_id, NULL, leave_no, org_code
FROM tmp128_leave;

INSERT INTO ehr.ehr_attendance_daily
  (id, employee_id, work_date, rule_id, rule_snapshot, shift_start, shift_end, first_in, last_out,
   late_minutes, early_minutes, absent_minutes, absent_hours, work_minutes, overtime_minutes, day_type,
   status, leave_id, leave_type, correction_status, remark, deleted, created_at, updated_at, org_code)
SELECT id, employee_id, work_date, rule_id, rule_snapshot, shift_start, shift_end, first_in, last_out,
       late_minutes, early_minutes, absent_minutes, absent_hours, work_minutes, overtime_minutes, day_type,
       status, leave_id, leave_type, correction_status, remark, 0, created_at, created_at, org_code
FROM tmp128_daily;

INSERT INTO ehr.ehr_attendance_punch
  (id, employee_id, punch_time, punch_type, source, device_no, location, remark, deleted, created_at)
SELECT id, employee_id, punch_time, punch_type, source, device_no, location, remark, 0, created_at
FROM tmp128_punch;

INSERT INTO ehr.ehr_attendance_correction
  (id, employee_id, work_date, type, punch_type, punch_time, overtime_id, hours, reason, status,
   approval_instance_id, applicant_account_id, applicant_name, approve_note, approved_at, deleted,
   created_at, updated_at, correction_no)
SELECT id, employee_id, work_date, type, punch_type, punch_time, overtime_id, hours, reason, status,
       approval_instance_id, applicant_account_id, applicant_name, approve_note, approved_at, 0,
       approved_at, approved_at, correction_no
FROM tmp128_correction;

INSERT INTO ehr.ehr_attendance_month
  (id, employee_id, month, should_days, actual_days, leave_days, overtime_hours, absent_days,
   late_minutes, early_minutes, absent_hours, work_hours, confirmed, unlock_reason, unlocked_at,
   unlocked_by, created_at, updated_at, org_code)
SELECT id, employee_id, month, should_days, actual_days, leave_days, overtime_hours, absent_days,
       late_minutes, early_minutes, absent_hours, work_hours, confirmed, '', NULL, NULL,
       '2026-11-01 00:00:00', '2026-11-01 00:00:00', org_code
FROM tmp128_month;

INSERT INTO ehr.ehr_leave_quota_log
  (id, quota_id, employee_id, leave_id, biz_key, action, days, before_available, after_available,
   operator_id, remark, deleted, created_at, updated_at, org_code)
SELECT id, quota_id, employee_id, leave_id, biz_key, action, days, before_available, after_available,
       operator_id, remark, 0, created_at, created_at, org_code
FROM tmp128_qlog;

INSERT INTO settings.appr_instance
  (id, template_id, template_code, template_version, biz_type, biz_name, biz_id, subject_id, biz_id_kind,
   biz_no, appr_no, title, applicant_id, applicant_name, applicant_org_id, org_path, form_data, snapshot,
   table_bindings, page_version, status, current_step, total_step, callback_status, callback_url,
   finished_at, deleted, created_at, updated_at, urge_count, last_urge_at)
SELECT id, template_id, template_code, IF(template_id = 9003, 2, 1), biz_type, biz_name, biz_id, subject_id,
       biz_id_kind, biz_no, appr_no, title, applicant_id, applicant_name, applicant_org_id, org_path,
       form_data, snapshot, table_bindings, NULL, status, current_step, total_step, callback_status,
       callback_url, finished_at, 0, created_at, created_at, 0, NULL
FROM tmp128_inst;

INSERT INTO settings.appr_task
  (id, instance_id, step_seq, step_name, node_id, node_seq, node_name, approver_id, approver_name,
   approver_source, delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode, seq_in_node,
   opinion, acted_at, due_at, deleted, created_at, updated_at, parent_node_id, branch_path, depth)
SELECT id, instance_id, step_seq, step_name, node_id, node_seq, node_name, approver_id, approver_name,
       approver_source, delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode, seq_in_node,
       opinion, acted_at, NULL, 0, created_at, acted_at, NULL, branch_path, depth
FROM tmp128_task;

INSERT INTO settings.appr_action
  (id, instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name, action, target_id,
   target_name, opinion, deleted, created_at, updated_at)
SELECT id, instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name, action, NULL,
       '', opinion, 0, created_at, created_at
FROM tmp128_act;

-- ---------------------------------------------------------------------------
-- 11. 校验输出
-- ---------------------------------------------------------------------------
SELECT 'daily' label, COUNT(*) cnt FROM tmp128_daily;
SELECT 'late_early' label, COUNT(*) cnt FROM tmp128_daily WHERE status IN ('LATE','EARLY','LATE_EARLY');
SELECT 'overtime_normal' label, COUNT(*) cnt FROM tmp128_overtime WHERE type = 'NORMAL';
SELECT 'overtime_restday' label, COUNT(*) cnt FROM tmp128_overtime WHERE type = 'RESTDAY';
SELECT 'correction' label, COUNT(*) cnt FROM tmp128_correction;
SELECT 'month' label, COUNT(*) cnt FROM tmp128_month WHERE confirmed = 1;
SELECT 'leave' label, COUNT(*) cnt FROM tmp128_leave;
SELECT 'leave_annual' label, COUNT(*) cnt FROM tmp128_leave WHERE leave_type = 'ANNUAL';
SELECT 'leave_compensatory' label, COUNT(*) cnt FROM tmp128_leave WHERE leave_type = 'COMPENSATORY';
SELECT 'leave_personal' label, COUNT(*) cnt FROM tmp128_leave WHERE leave_type = 'PERSONAL';
SELECT 'leave_marriage' label, COUNT(*) cnt FROM tmp128_leave WHERE leave_type = 'MARRIAGE';
SELECT 'leave_maternity' label, COUNT(*) cnt FROM tmp128_leave WHERE leave_type = 'MATERNITY';
SELECT 'leave_paternity' label, COUNT(*) cnt FROM tmp128_leave WHERE leave_type = 'PATERNITY';
SELECT 'quota_annual_before_2026_remaining' label, CAST(SUM(GREATEST(0, total_days - used_days - frozen_days)) AS CHAR) cnt FROM tmp128_quota WHERE leave_type = 'ANNUAL' AND year < 2026;
SELECT 'quota_comp_max_remaining' label, CAST(MAX(GREATEST(0, total_days - used_days - frozen_days)) AS CHAR) cnt FROM tmp128_quota WHERE leave_type = 'COMPENSATORY';
SELECT 'appr_instance' label, COUNT(*) cnt FROM tmp128_inst;
SELECT 'appr_task' label, COUNT(*) cnt FROM tmp128_task;
SELECT 'appr_action' label, COUNT(*) cnt FROM tmp128_act;
SELECT 'result' label, 'PROD-OK' cnt;
