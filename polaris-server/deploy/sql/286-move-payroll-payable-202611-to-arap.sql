-- 286 修复发薪应付单误写付款表（PAY-202611-9632）
-- 背景：/payables/create 曾错误调用 paymentService.create()，导致应付单写进 fin_payment(FK 号段)，
--       「发放付款」页一张薪资单出现 2 行。代码已改为 arApService.create()，本脚本迁移存量错单。
-- 幂等：先建备份表，按精确 no/contract_no 判断，重复执行不重复插入/删除。
SET NAMES utf8mb4;

USE polaris_finance;

-- 1) 备份错单
CREATE TABLE IF NOT EXISTS bak_286_fin_payment AS SELECT * FROM fin_payment WHERE 1=0;
INSERT INTO bak_286_fin_payment
SELECT * FROM fin_payment
WHERE no='FK-20261215-900008' AND source_doc_no IS NULL AND contract_no='PAY-202611-9632'
  AND id NOT IN (SELECT id FROM bak_286_fin_payment);

-- 2) 迁到应付表：应付号 YF-20261215-900008，固定高位 ID，保留原始创建时间
INSERT INTO fin_ar_ap
  (id, no, party, type, amount, contract_no, payment_plan_no, voucher_no, status,
   date, subject, summary, file_ids, payment_stage, invoice_no, invoice_type, credit_days,
   due_date, creator, dept, written_off_amount, org_code, created_at, updated_at, deleted)
SELECT
  8180000000000000001, 'YF-20261215-900008', party, 'AP', amount, contract_no, NULL, NULL, 'APPROVED',
  DATE(created_at), '工资费用',
  CONCAT('薪资发放应付 · ', contract_no),
  NULL, NULL, '', '', NULL,
  NULL, 'system', NULL, 0, org_code, created_at, NOW(), 0
FROM fin_payment
WHERE no='FK-20261215-900008' AND source_doc_no IS NULL AND contract_no='PAY-202611-9632'
  AND NOT EXISTS (SELECT 1 FROM fin_ar_ap WHERE no='YF-20261215-900008');

-- 3) 回写薪资单应付单号
UPDATE ehr.ehr_payroll
SET payable_no='YF-20261215-900008'
WHERE no='PAY-202611-9632' AND payable_no='FK-20261215-900008';

-- 4) 删除付款表中的错单（仅当应付表已存在迁移单时）
DELETE FROM fin_payment
WHERE no='FK-20261215-900008' AND source_doc_no IS NULL AND contract_no='PAY-202611-9632'
  AND EXISTS (SELECT 1 FROM fin_ar_ap WHERE no='YF-20261215-900008');

-- 5) 验证
SELECT 'bak' t, COUNT(*) c FROM bak_286_fin_payment
UNION ALL SELECT 'arap_migrated', COUNT(*) FROM fin_ar_ap WHERE no='YF-20261215-900008'
UNION ALL SELECT 'payment_wrong_left', COUNT(*) FROM fin_payment WHERE no='FK-20261215-900008'
UNION ALL SELECT 'payroll_payable_fixed', COUNT(*) FROM ehr.ehr_payroll WHERE no='PAY-202611-9632' AND payable_no='YF-20261215-900008';
