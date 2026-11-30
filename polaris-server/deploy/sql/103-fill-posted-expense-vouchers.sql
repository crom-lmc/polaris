-- 103-fill-posted-expense-vouchers.sql
-- 补全 2026 年已过账/已付款但缺凭证的报销单：补建凭证并回写 fin_expense.voucher_no。
-- 与 101 脚本口径一致，号段改用 9300xx / ID 段 3000000000010...，避免与既有凭证冲突。
-- 幂等：源单据按 (source_type='EXPENSE', source_no) NOT EXISTS 判定，回填带 voucher_no 空值条件。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本。

-- ============ 0. 备份 ============
DROP TABLE IF EXISTS polaris_finance.bak_103_fin_expense;
CREATE TABLE polaris_finance.bak_103_fin_expense AS SELECT * FROM polaris_finance.fin_expense;
DROP TABLE IF EXISTS polaris_finance.bak_103_fin_voucher;
CREATE TABLE polaris_finance.bak_103_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher;

-- ============ 1. 补建凭证 ============
INSERT IGNORE INTO polaris_finance.fin_voucher
 (`id`,`no`,`voucher_type`,`source_type`,`source_no`,`summary`,`subject`,`amount`,`status`,`date`,
  `creator`,`reviewer`,`poster`,`dept`,`contract_no`,`file_ids`,`org_code`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000010000000 + CAST(x.rn AS UNSIGNED),
       CONCAT('PZ-', YEAR(x.date), '-', LPAD(930000 + x.rn, 6, '0')),
       'BX', 'EXPENSE', x.no,
       CONCAT(x.applicant, '报销', COALESCE(NULLIF(x.reason, ''), x.expense_type)),
       COALESCE(NULLIF(x.subject, ''), NULLIF(x.subject_code, ''), '660201'),
       x.amount, 'POSTED', x.date,
       COALESCE(NULLIF(x.applicant, ''), '王浩然'), '曹颖', '崔雪梅', x.dept, '', '',
       x.org_code, CONCAT(x.date, ' 10:00:00'), CONCAT(x.date, ' 10:00:00'), 0
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT e.* FROM polaris_finance.fin_expense e
     WHERE e.deleted = 0 AND e.status IN ('POSTED', 'PAID')
       AND (e.voucher_no IS NULL OR e.voucher_no = '')
       AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_voucher v
                        WHERE v.deleted = 0 AND v.source_type = 'EXPENSE' AND v.source_no = e.no)
     ORDER BY e.date, e.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- ============ 2. 回填凭证号 ============
UPDATE polaris_finance.fin_expense e
JOIN polaris_finance.fin_voucher v ON v.deleted = 0 AND v.source_type = 'EXPENSE' AND v.source_no = e.no
SET e.voucher_no = v.no
WHERE e.deleted = 0 AND e.status IN ('POSTED', 'PAID')
  AND (e.voucher_no IS NULL OR e.voucher_no = '');

-- ============ 3. 复核：0 ============
SELECT 'EXPENSE_POSTED_NO_VOUCHER' chk, COUNT(*) n
  FROM polaris_finance.fin_expense
 WHERE deleted = 0 AND status IN ('POSTED', 'PAID') AND (voucher_no IS NULL OR voucher_no = '')
UNION ALL
SELECT 'VOUCHER_ROW_MISSING', COUNT(*)
  FROM polaris_finance.fin_expense e
 WHERE e.deleted = 0 AND e.voucher_no <> ''
   AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_voucher v WHERE v.deleted = 0 AND v.no = e.voucher_no);
