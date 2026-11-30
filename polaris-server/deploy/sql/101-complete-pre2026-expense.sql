-- 101-complete-pre2026-expense.sql
-- 2026 年以前报销链闭环补齐：补凭证、统一付款完成、审批单转已通过并同步快照。
-- 幂等：固定 ID + INSERT IGNORE；状态更新带条件，可重复执行。

SET SESSION group_concat_max_len = 1000000;

-- ============ 0. 备份 ============
DROP TABLE IF EXISTS polaris_finance.bak_101_fin_expense;
CREATE TABLE polaris_finance.bak_101_fin_expense AS SELECT * FROM polaris_finance.fin_expense;
DROP TABLE IF EXISTS polaris_finance.bak_101_fin_voucher;
CREATE TABLE polaris_finance.bak_101_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher;
DROP TABLE IF EXISTS settings.bak_101_appr_instance;
CREATE TABLE settings.bak_101_appr_instance AS SELECT * FROM settings.appr_instance;

-- ============ 1. 缺凭证的报销单补建凭证 ============
INSERT IGNORE INTO polaris_finance.fin_voucher
 (`id`,`no`,`voucher_type`,`source_type`,`source_no`,`summary`,`subject`,`amount`,`status`,`date`,
  `creator`,`reviewer`,`poster`,`dept`,`contract_no`,`file_ids`,`org_code`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000009000000 + CAST(x.rn AS UNSIGNED),
       CONCAT('PZ-', YEAR(x.date), '-', LPAD(920000 + x.rn, 6, '0')),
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
     WHERE e.deleted = 0 AND e.created_at < '2026-01-01'
       AND (e.voucher_no IS NULL OR e.voucher_no = '')
     ORDER BY e.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 报销单回填凭证号
UPDATE polaris_finance.fin_expense e
JOIN polaris_finance.fin_voucher v ON v.deleted = 0 AND v.source_type = 'EXPENSE' AND v.source_no = e.no
SET e.voucher_no = v.no
WHERE e.deleted = 0 AND e.created_at < '2026-01-01'
  AND (e.voucher_no IS NULL OR e.voucher_no = '');

-- 历史报销统一付款完成
UPDATE polaris_finance.fin_expense
SET status = 'PAID'
WHERE deleted = 0 AND created_at < '2026-01-01' AND status <> 'PAID';

-- ============ 2. 报销审批统一已通过并同步快照 ============
UPDATE settings.appr_instance
SET status = 1,
    current_step = total_step,
    callback_status = 2,
    finished_at = COALESCE(finished_at, updated_at),
    form_data = JSON_SET(form_data, '$.status', 'PAID')
WHERE deleted = 0 AND created_at < '2026-01-01'
  AND biz_type IN ('finance.expense','finance.expense.senior')
  AND (status <> 1 OR JSON_EXTRACT(form_data, '$.status') <> 'PAID');

UPDATE settings.appr_task t
JOIN settings.appr_instance a ON a.id = t.instance_id
SET t.status = 1, t.acted_at = COALESCE(t.acted_at, a.finished_at, a.updated_at)
WHERE a.deleted = 0 AND a.created_at < '2026-01-01'
  AND a.biz_type IN ('finance.expense','finance.expense.senior') AND t.status = 0;

-- ============ 3. 复核：全部应为 0 ============
SELECT 'EXPENSE_NOT_PAID' chk, COUNT(*) n FROM polaris_finance.fin_expense WHERE deleted=0 AND created_at<'2026-01-01' AND status<>'PAID'
UNION ALL SELECT 'EXPENSE_NO_VOUCHER', COUNT(*) FROM polaris_finance.fin_expense WHERE deleted=0 AND created_at<'2026-01-01' AND (voucher_no IS NULL OR voucher_no='')
UNION ALL SELECT 'EXPENSE_VOUCHER_MISSING_ROW', COUNT(*) FROM polaris_finance.fin_expense e WHERE e.deleted=0 AND e.created_at<'2026-01-01' AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_voucher v WHERE v.deleted=0 AND v.no=e.voucher_no)
UNION ALL SELECT 'EXPENSE_APPR_NOT_APPROVED', COUNT(*) FROM settings.appr_instance WHERE deleted=0 AND created_at<'2026-01-01' AND biz_type IN ('finance.expense','finance.expense.senior') AND status<>1
UNION ALL SELECT 'EXPENSE_APPR_STATUS_STALE', COUNT(*) FROM settings.appr_instance WHERE deleted=0 AND created_at<'2026-01-01' AND biz_type IN ('finance.expense','finance.expense.senior') AND JSON_EXTRACT(form_data,'$.status')<>'PAID';
