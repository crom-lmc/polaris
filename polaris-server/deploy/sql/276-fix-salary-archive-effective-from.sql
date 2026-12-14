-- 修正薪资档案生效日期：按员工入职日期裁剪
-- 规则：hire_date < 2022-01-01 -> 2022-01-01；否则 -> hire_date 当天
-- 幂等：先备份旧值，再只更新不符合规则的行；可重复执行

USE ehr;

-- 1) 备份旧生效日期（便于回滚：UPDATE bak 表回填即可）
DROP TABLE IF EXISTS bak_20261214_archive_eff;
CREATE TABLE bak_20261214_archive_eff AS
SELECT a.id, a.emp_no, a.effective_from AS old_effective_from
FROM ehr_salary_archive a
WHERE a.deleted = 0;

-- 2) 按规则更新（仅 hire_date 非空且当前值 != 规则值的行）
UPDATE ehr_salary_archive a
JOIN ehr_employee e ON e.emp_no = a.emp_no AND e.deleted = 0
SET a.effective_from = CASE
      WHEN e.hire_date < '2022-01-01' THEN '2022-01-01'
      ELSE e.hire_date
    END
WHERE a.deleted = 0
  AND e.hire_date IS NOT NULL
  AND a.effective_from <> CASE
      WHEN e.hire_date < '2022-01-01' THEN '2022-01-01'
      ELSE e.hire_date
    END;

-- 3) 验证：理论上应为 0
SELECT 'mismatch_after' t, COUNT(*) c
FROM ehr.ehr_salary_archive a
JOIN ehr.ehr_employee e ON e.emp_no = a.emp_no AND e.deleted = 0
WHERE a.deleted = 0 AND e.hire_date IS NOT NULL
  AND a.effective_from <> CASE
      WHEN e.hire_date < '2022-01-01' THEN '2022-01-01'
      ELSE e.hire_date
    END;

-- 4) 抽查 A0114
SELECT 'A0114' t, e.emp_no, e.hire_date, a.effective_from
FROM ehr.ehr_employee e JOIN ehr.ehr_salary_archive a ON a.emp_no = e.emp_no AND a.deleted = 0
WHERE e.emp_no = 'A0114';

-- 5) 更新后的年份分布
SELECT 'eff_year_dist' t, YEAR(effective_from) y, COUNT(*) c
FROM ehr.ehr_salary_archive WHERE deleted = 0 GROUP BY YEAR(effective_from) ORDER BY y;
