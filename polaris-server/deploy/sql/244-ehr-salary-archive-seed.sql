-- 244 薪资档案种子数据（2026-12-13）
-- 给财务中心在职有账号员工建薪资档案（五项收入 + 工资卡快照），便于发薪闭环演示。
-- MySQL 5.7 无窗口函数，用会话变量 @rn 生成固定序号。
-- 幂等：NOT EXISTS 按 employee_id 跳过已存在；可重复执行。执行库 ehr。

USE ehr;

SET @rn := 0;
INSERT INTO ehr_salary_archive
  (id, employee_id, emp_no, name, org_code,
   base_salary, position_salary, allowance, performance_salary, seniority_salary,
   bank_account, bank_name, bank_branch, effective_from, status,
   deleted, created_at, updated_at)
SELECT
  2026142000000000000 + (@rn := @rn + 1),
  e.id, e.emp_no, e.name, e.org_code,
  8000.00, 3000.00, 1000.00, 2000.00, 500.00,
  IFNULL(b.account_no, ''), IFNULL(b.bank, ''), IFNULL(b.branch, ''),
  '2026-01-01', 'ACTIVE', 0, NOW(), NOW()
FROM ehr_employee e
LEFT JOIN ehr_emp_bank b ON b.employee_id = e.id AND b.is_primary = 1 AND b.deleted = 0
WHERE e.deleted = 0 AND e.status <> 60 AND e.account_id IS NOT NULL
  AND e.org_code LIKE 'XC00010003%'
  AND NOT EXISTS (SELECT 1 FROM ehr_salary_archive a WHERE a.employee_id = e.id)
ORDER BY e.org_code, e.id;

SELECT '=== 薪资档案种子数 ===' AS x;
SELECT COUNT(*) AS cnt, SUM(status='ACTIVE') AS active FROM ehr_salary_archive;
SELECT '244 salary archive seed done' AS result;
