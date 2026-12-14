-- 250 全员薪资档案（含离职）+ 考勤生成核算单 + 确认调度顺延（2026-12-13）
-- 需求一：给所有人（含离职人员）生成薪资档案；档案列表状态列显示「已离职」。
-- 需求二：薪资核算单按月度考勤生成，仅在核算月份的次月 10 号及之后可生成/编辑/提交。
-- 需求三：考勤扣款按分钟精确折算：固定工资 / 月应出勤天数 / 640 × 缺勤分钟。
-- 由于核算单 10 号起才可生成，薪资确认待办由 10 号顺延到 11 号，自动确认由 12 号顺延到 13 号。
-- 幂等：存量表按 information_schema 判断后加列；档案按 employee_id 跳过已存在；调度按 handler 更新。
-- 执行库：ehr / settings / polaris_job（均在同一 MySQL 实例 106 上）。

-- ==================== 一、EHR 表结构 ====================
USE ehr;

SET @db = 'ehr';
SET @tbl = 'ehr_payroll_item';

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='attendance_deduct');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `attendance_deduct` decimal(12,2) NOT NULL DEFAULT ''0.00'' COMMENT ''考勤缺勤扣款（固定工资/应出勤天数/640*缺勤分钟）'' AFTER `other_deduct`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='should_days');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `should_days` decimal(6,2) NOT NULL DEFAULT ''0.00'' COMMENT ''月度考勤-应出勤天数'' AFTER `attendance_deduct`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='actual_days');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `actual_days` decimal(6,2) NOT NULL DEFAULT ''0.00'' COMMENT ''月度考勤-实际出勤天数'' AFTER `should_days`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='leave_days');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `leave_days` decimal(6,2) NOT NULL DEFAULT ''0.00'' COMMENT ''月度考勤-请假天数'' AFTER `actual_days`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='absent_days');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `absent_days` decimal(6,2) NOT NULL DEFAULT ''0.00'' COMMENT ''月度考勤-缺勤天数'' AFTER `leave_days`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='absent_minutes');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `absent_minutes` int(11) NOT NULL DEFAULT ''0'' COMMENT ''月度考勤-缺勤分钟数（按日结果精确汇总）'' AFTER `absent_days`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='late_minutes');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `late_minutes` int(11) NOT NULL DEFAULT ''0'' COMMENT ''月度考勤-迟到分钟数'' AFTER `absent_minutes`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='overtime_hours');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `overtime_hours` decimal(6,2) NOT NULL DEFAULT ''0.00'' COMMENT ''月度考勤-加班小时数'' AFTER `late_minutes`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='attendance_confirmed');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `attendance_confirmed` tinyint(4) NOT NULL DEFAULT ''0'' COMMENT ''月度考勤是否已确认：0未确认/1已确认'' AFTER `overtime_hours`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- ==================== 二、全员薪资档案（含离职） ====================
-- 备份档案表结构/数据快照（幂等）
CREATE TABLE IF NOT EXISTS `bak_250_ehr_salary_archive` LIKE `ehr_salary_archive`;
INSERT INTO `bak_250_ehr_salary_archive`
SELECT a.* FROM `ehr_salary_archive` a
WHERE NOT EXISTS (SELECT 1 FROM `bak_250_ehr_salary_archive` b WHERE b.id = a.id);

-- 存量档案同步员工生命周期：已离职 → INACTIVE，其他 → ACTIVE；生效日期缺失时回填入职日
UPDATE `ehr_salary_archive` a
JOIN `ehr_employee` e ON e.id = a.employee_id AND e.deleted = 0
SET a.status = IF(e.status = 60, 'INACTIVE', 'ACTIVE'),
    a.effective_from = COALESCE(a.effective_from, e.hire_date)
WHERE a.deleted = 0;

-- 补齐所有未建档员工（含已离职）：五项收入默认 0，工资卡取员工主卡，后续由 HR 维护
SET @rn := 0;
INSERT INTO `ehr_salary_archive`
  (id, employee_id, emp_no, name, org_code,
   base_salary, position_salary, allowance, performance_salary, seniority_salary,
   bank_account, bank_name, bank_branch, effective_from, status,
   deleted, created_at, updated_at)
SELECT
  2026160000000000000 + (@rn := @rn + 1),
  e.id, e.emp_no, e.name, e.org_code,
  0.00, 0.00, 0.00, 0.00, 0.00,
  IFNULL(b.account_no, ''), IFNULL(b.bank, ''), IFNULL(b.branch, ''),
  e.hire_date, IF(e.status = 60, 'INACTIVE', 'ACTIVE'),
  0, NOW(), NOW()
FROM `ehr_employee` e
LEFT JOIN `ehr_emp_bank` b ON b.employee_id = e.id AND b.is_primary = 1 AND b.deleted = 0
WHERE e.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM `ehr_salary_archive` a WHERE a.employee_id = e.id AND a.deleted = 0)
ORDER BY e.id;

-- ==================== 三、消息文案（settings） ====================
USE settings;

CREATE TABLE IF NOT EXISTS `bak_250_cfg_notice_rule` AS SELECT * FROM `cfg_notice_rule` WHERE 1=0;
INSERT INTO `bak_250_cfg_notice_rule`
SELECT r.* FROM `cfg_notice_rule` r WHERE r.code='ehr.payroll.confirm'
  AND NOT EXISTS (SELECT 1 FROM `bak_250_cfg_notice_rule` b WHERE b.id=r.id);

UPDATE `cfg_notice_rule`
SET content_tpl = '请确认 {period} 薪资明细。每月 13 号 18:00 前未确认的，系统将自动确认。点击本待办可查看并确认本人薪资。',
    updated_at = NOW()
WHERE code='ehr.payroll.confirm' AND deleted=0;

-- ==================== 四、调度顺延（polaris_job） ====================
USE polaris_job;

CREATE TABLE IF NOT EXISTS `bak_250_job_info` AS SELECT * FROM `job_info` WHERE 1=0;
INSERT INTO `bak_250_job_info`
SELECT j.* FROM `job_info` j WHERE j.handler IN ('payrollConfirmNotice','payrollConfirmAuto')
  AND NOT EXISTS (SELECT 1 FROM `bak_250_job_info` b WHERE b.id=j.id);

UPDATE `job_info`
SET cron_expr = '0 0 9 11 * ?',
    description = '每月 11 号 09:00 给已进入财务/发放环节的薪资单员工发确认待办（核算单 10 号起生成，13 号 18:00 前未确认自动确认）',
    next_fire_time = '2027-01-11 09:00:00',
    updated_at = NOW()
WHERE handler='payrollConfirmNotice' AND deleted=0;

UPDATE `job_info`
SET cron_expr = '0 0 18 13 * ?',
    description = '每月 13 号 18:00 自动确认上月仍未确认的薪资明细，并逐人精确置读确认待办',
    next_fire_time = '2027-01-13 18:00:00',
    updated_at = NOW()
WHERE handler='payrollConfirmAuto' AND deleted=0;

-- ==================== 五、核对 ====================
SELECT '=== 档案总数 / 离职档案数 ===' AS x;
SELECT COUNT(*) AS archive_total,
       SUM(status='INACTIVE') AS left_archive,
       SUM(status='ACTIVE') AS active_archive
FROM ehr.ehr_salary_archive WHERE deleted=0;
SELECT COUNT(*) AS employees_without_archive
FROM ehr.ehr_employee e
WHERE e.deleted=0
  AND NOT EXISTS (SELECT 1 FROM ehr.ehr_salary_archive a WHERE a.employee_id=e.id AND a.deleted=0);
SELECT COLUMN_NAME,COLUMN_TYPE FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA='ehr' AND TABLE_NAME='ehr_payroll_item'
  AND COLUMN_NAME IN ('attendance_deduct','should_days','actual_days','absent_days','absent_minutes','attendance_confirmed');
SELECT id,handler,cron_expr,status FROM polaris_job.job_info WHERE handler IN ('payrollConfirmNotice','payrollConfirmAuto');
SELECT '250 payroll archive all and attendance deduct done' AS result;
