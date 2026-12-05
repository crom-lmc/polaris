-- 批次 218：2026-12-01 之前的报销单统一置为「已付款」
-- 口径与 ExpenseServiceImpl.pay() 一致：仅 POSTED → PAID，不额外生成付款单；12 月单据保持原状。
-- 幂等：备份表按 id 去重；UPDATE 自带状态条件，重跑不产生额外变更。
USE polaris_finance;

CREATE TABLE IF NOT EXISTS bak_218_fin_expense AS SELECT * FROM fin_expense WHERE 1 = 0;

INSERT INTO bak_218_fin_expense
SELECT e.* FROM fin_expense e
WHERE e.deleted = 0 AND e.date < '2026-12-01'
  AND NOT EXISTS (SELECT 1 FROM bak_218_fin_expense b WHERE b.id = e.id);

UPDATE fin_expense
SET status = 'PAID', updated_at = NOW()
WHERE deleted = 0 AND date < '2026-12-01' AND status = 'POSTED';

SELECT status, COUNT(*) c, MIN(date) min_d, MAX(date) max_d
FROM fin_expense WHERE deleted = 0 GROUP BY status;

SELECT COUNT(*) before_dec_posted
FROM fin_expense WHERE deleted = 0 AND date < '2026-12-01' AND status = 'POSTED';

SELECT COUNT(*) in_dec FROM fin_expense WHERE deleted = 0 AND date >= '2026-12-01';

SELECT COUNT(*) backup_rows FROM bak_218_fin_expense;
