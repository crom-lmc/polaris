-- 104-seed-attachments.sql
-- 历史造数单据附件补齐（2022-2026）：业务表 file_ids + 审批单 form_data 附件字段
-- 口径：
--   1. PDF 模板已落到文件服务存储目录 209:/opt/polaris/uploads/file/seed-templates/*.pdf
--   2. 每张单据持有独立 file_object 元数据（秒传共享模板字节），created_at 取业务单据创建时间，
--      因此 2022 年单据的附件上传日期就是 2022 年；业务单据日期可能在未来（如 2027 年付款计划），
--      但附件是造数时实际上传的，统一 LEAST(业务创建时间, NOW()) 截到执行当天，避免出现未来上传日期。
--   3. 固定 ID 段 41xx~46xx（与现有雪花 ID 3.8e17 隔离）；INSERT IGNORE + 空 file_ids 条件保证幂等。
--   4. 审批单 form_data 同步写入 $.fileIds（其中采购计划配置是 TABLE source，另写带前缀 key）。
-- 执行：mysql --default-character-set=utf8mb4 < 104-seed-attachments.sql
-- 试跑：把末尾 COMMIT; 替换为 ROLLBACK; 后执行。

-- ========== 备份（DDL 隐式提交，放在事务外） ==========
CREATE TABLE IF NOT EXISTS polaris_contract.bak_104_contract_purchase_plan AS SELECT * FROM polaris_contract.contract_purchase_plan;
CREATE TABLE IF NOT EXISTS polaris_contract.bak_104_contract_header AS SELECT * FROM polaris_contract.contract_header;
CREATE TABLE IF NOT EXISTS polaris_contract.bak_104_contract_payment_plan AS SELECT * FROM polaris_contract.contract_payment_plan;
CREATE TABLE IF NOT EXISTS polaris_contract.bak_104_contract_acceptance AS SELECT * FROM polaris_contract.contract_acceptance;
CREATE TABLE IF NOT EXISTS polaris_contract.bak_104_contract_sign AS SELECT * FROM polaris_contract.contract_sign;
CREATE TABLE IF NOT EXISTS polaris_finance.bak_104_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher;
CREATE TABLE IF NOT EXISTS polaris_finance.bak_104_fin_expense AS SELECT * FROM polaris_finance.fin_expense;
CREATE TABLE IF NOT EXISTS polaris_finance.bak_104_fin_ar_ap AS SELECT * FROM polaris_finance.fin_ar_ap;
CREATE TABLE IF NOT EXISTS polaris_finance.bak_104_fin_payment AS SELECT * FROM polaris_finance.fin_payment;
CREATE TABLE IF NOT EXISTS settings.bak_104_appr_instance AS SELECT id, form_data FROM settings.appr_instance;
CREATE TABLE IF NOT EXISTS polaris_file.bak_104_file_object AS SELECT * FROM polaris_file.file_object;
CREATE TABLE IF NOT EXISTS settings.seed_104_appr_attachment_map (
  appr_id BIGINT NOT NULL PRIMARY KEY,
  file_id BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

START TRANSACTION;

-- ========== 1. 合同域：为每个单据创建附件元数据 ==========
SET @rn = 4100000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'contract_attachment', 'PRIVATE', CONCAT('采购计划-', no, '.pdf'),
       'application/pdf', 799, '97c99e1a7d8e05dcab11e3f673b3d1afaccf145521817bba5895431792859507',
       'seed-templates/contract_purchase_plan.pdf', 'CONTRACT_PURCHASE_PLAN', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_contract.contract_purchase_plan
WHERE file_ids IS NULL OR file_ids = '';

SET @rn = 4150000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'contract_attachment', 'PRIVATE', CONCAT('采购合同-', no, '.pdf'),
       'application/pdf', 803, 'bdd686ee1c18cf823784d4c1d11c5e82a3a1e00884f006f4e6fd248dec418d3f',
       'seed-templates/contract_header_purchase.pdf', 'CONTRACT_HEADER', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_contract.contract_header
WHERE type = 'PURCHASE' AND (file_ids IS NULL OR file_ids = '');

SET @rn = 4160000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'contract_attachment', 'PRIVATE', CONCAT('销售合同-', no, '.pdf'),
       'application/pdf', 800, 'e6c4098c418ebedae093887fb7f5c95749c1f1a8ce67e944565a74b074f658ec',
       'seed-templates/contract_header_sales.pdf', 'CONTRACT_HEADER', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_contract.contract_header
WHERE type = 'SALES' AND (file_ids IS NULL OR file_ids = '');

SET @rn = 4200000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'contract_attachment', 'PRIVATE', CONCAT('收付款计划-', no, '.pdf'),
       'application/pdf', 808, 'c1c241d2e02ae0f6c7303f9e9f3d31c90b648433b402dbb7852b9e9a6163d9d9',
       'seed-templates/contract_payment_plan.pdf', 'CONTRACT_PAYMENT_PLAN', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_contract.contract_payment_plan
WHERE file_ids IS NULL OR file_ids = '';

SET @rn = 4250000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'contract_attachment', 'PRIVATE', CONCAT('验收单-', no, '.pdf'),
       'application/pdf', 803, 'dad7d1317cba7d27c47fafebe5f0be640819f09cc4d10f66455f1d2b7d7df6af',
       'seed-templates/contract_acceptance.pdf', 'CONTRACT_ACCEPTANCE', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_contract.contract_acceptance
WHERE file_ids IS NULL OR file_ids = '';

SET @rn = 4300000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'contract_attachment', 'PRIVATE', CONCAT('签收单-', no, '.pdf'),
       'application/pdf', 802, 'e5dbd7022a1bd1183361061fcb455001af4b40cdf973ad44a3b3faa3100d6c40',
       'seed-templates/contract_sign.pdf', 'CONTRACT_SIGN', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_contract.contract_sign
WHERE file_ids IS NULL OR file_ids = '';

-- ========== 2. 财务域：为每个单据创建附件元数据 ==========
SET @rn = 4350000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'finance_expense_attachment', 'PRIVATE', CONCAT('会计凭证-', no, '.pdf'),
       'application/pdf', 804, '84823c7d6502f3aeadb0125971784af7a71bad3c81465c638e856b46ceaabaf6',
       'seed-templates/finance_voucher.pdf', 'FIN_VOUCHER', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_finance.fin_voucher
WHERE file_ids IS NULL OR file_ids = '';

SET @rn = 4400000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'finance_expense_attachment', 'PRIVATE', CONCAT('报销单-', no, '.pdf'),
       'application/pdf', 799, '2771a9e48645efd0f61b81066c50a189cc4b80ea6a1c91184ec10861e4576c25',
       'seed-templates/finance_expense.pdf', 'FIN_EXPENSE', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_finance.fin_expense
WHERE file_ids IS NULL OR file_ids = '';

SET @rn = 4450000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'finance_expense_attachment', 'PRIVATE', CONCAT('应收应付-', no, '.pdf'),
       'application/pdf', 806, '73702006a65aa23143bac6c66018f95bcb3b0c1a693e38e51055e701d7fc580d',
       'seed-templates/finance_ar_ap.pdf', 'FIN_AR_AP', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_finance.fin_ar_ap
WHERE file_ids IS NULL OR file_ids = '';

SET @rn = 4500000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'finance_expense_attachment', 'PRIVATE', CONCAT('收付款单-', no, '.pdf'),
       'application/pdf', 800, 'e2e2bf3062e3e95d92ad6908a346fa87e3cd9eabf451fbcc92bf974c9072d60c',
       'seed-templates/finance_payment.pdf', 'FIN_PAYMENT', CAST(id AS CHAR), 0, 'NORMAL', LEAST(created_at, NOW())
FROM polaris_finance.fin_payment
WHERE file_ids IS NULL OR file_ids = '';

-- ========== 3. 回写业务表 file_ids ==========
UPDATE polaris_contract.contract_purchase_plan p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'CONTRACT_PURCHASE_PLAN' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4100000000000000000 AND 4149999999999999999;

UPDATE polaris_contract.contract_header p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'CONTRACT_HEADER' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4150000000000000000 AND 4199999999999999999;

UPDATE polaris_contract.contract_payment_plan p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'CONTRACT_PAYMENT_PLAN' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4200000000000000000 AND 4249999999999999999;

UPDATE polaris_contract.contract_acceptance p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'CONTRACT_ACCEPTANCE' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4250000000000000000 AND 4299999999999999999;

UPDATE polaris_contract.contract_sign p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'CONTRACT_SIGN' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4300000000000000000 AND 4349999999999999999;

UPDATE polaris_finance.fin_voucher p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'FIN_VOUCHER' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4350000000000000000 AND 4399999999999999999;

UPDATE polaris_finance.fin_expense p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'FIN_EXPENSE' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4400000000000000000 AND 4449999999999999999;

UPDATE polaris_finance.fin_ar_ap p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'FIN_AR_AP' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4450000000000000000 AND 4499999999999999999;

UPDATE polaris_finance.fin_payment p
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'FIN_PAYMENT' AND f.owner_id = CAST(p.id AS CHAR)
SET p.file_ids = CAST(f.id AS CHAR)
WHERE (p.file_ids IS NULL OR p.file_ids = '') AND f.id BETWEEN 4500000000000000000 AND 4549999999999999999;

-- ========== 4. 有业务单据的审批单：form_data 同步附件字段 ==========
-- 采购计划：配置是 TABLE source，key = contract_purchase_plan.file_ids；同时写 FORM 口径 fileIds
UPDATE settings.appr_instance ai
JOIN polaris_contract.contract_purchase_plan p ON p.id = CAST(ai.biz_id AS UNSIGNED)
SET ai.form_data = JSON_SET(JSON_SET(COALESCE(ai.form_data, '{}'), '$.fileIds', p.file_ids),
                            '$."contract_purchase_plan.file_ids"', p.file_ids)
WHERE ai.biz_type = 'contract.plan' AND p.file_ids IS NOT NULL AND p.file_ids <> '' AND JSON_VALID(ai.form_data);

-- 采购/销售合同、收付款计划（按 biz_id 数字）、报销、应收应付：FORM 口径 fileIds
UPDATE settings.appr_instance ai
JOIN polaris_contract.contract_header p ON p.id = CAST(ai.biz_id AS UNSIGNED)
SET ai.form_data = JSON_SET(COALESCE(ai.form_data, '{}'), '$.fileIds', p.file_ids)
WHERE ai.biz_type IN ('contract.purchase', 'contract.sales') AND p.file_ids IS NOT NULL AND p.file_ids <> '' AND JSON_VALID(ai.form_data);

UPDATE settings.appr_instance ai
JOIN polaris_contract.contract_payment_plan p ON p.id = CAST(ai.biz_id AS UNSIGNED)
SET ai.form_data = JSON_SET(COALESCE(ai.form_data, '{}'), '$.fileIds', p.file_ids)
WHERE ai.biz_type IN ('contract.payment', 'contract.receipt') AND ai.biz_id REGEXP '^[0-9]+$'
  AND p.file_ids IS NOT NULL AND p.file_ids <> '' AND JSON_VALID(ai.form_data);

-- 付款/收款造数审批单 biz_id 是单号（FK-/SK-），按 biz_no 关联
UPDATE settings.appr_instance ai
JOIN polaris_contract.contract_payment_plan p ON p.no = ai.biz_no
SET ai.form_data = JSON_SET(COALESCE(ai.form_data, '{}'), '$.fileIds', p.file_ids)
WHERE ai.biz_type IN ('contract.payment', 'contract.receipt') AND ai.biz_id NOT REGEXP '^[0-9]+$'
  AND p.file_ids IS NOT NULL AND p.file_ids <> '' AND JSON_VALID(ai.form_data);

UPDATE settings.appr_instance ai
JOIN polaris_finance.fin_expense p ON p.id = CAST(ai.biz_id AS UNSIGNED)
SET ai.form_data = JSON_SET(COALESCE(ai.form_data, '{}'), '$.fileIds', p.file_ids)
WHERE ai.biz_type = 'finance.expense' AND p.file_ids IS NOT NULL AND p.file_ids <> '' AND JSON_VALID(ai.form_data);

UPDATE settings.appr_instance ai
JOIN polaris_finance.fin_ar_ap p ON p.id = CAST(ai.biz_id AS UNSIGNED)
SET ai.form_data = JSON_SET(COALESCE(ai.form_data, '{}'), '$.fileIds', p.file_ids)
WHERE ai.biz_type = 'finance.ar_ap' AND p.file_ids IS NOT NULL AND p.file_ids <> '' AND JSON_VALID(ai.form_data);

-- ========== 5. 无业务单据的审批单（项目/EHR/CMS）：单独建附件并写 form_data ==========
SET @rn = 4600000000000000000;
INSERT IGNORE INTO polaris_file.file_object
  (id, biz_type, visibility, original_name, content_type, size, sha256, storage_path,
   owner_type, owner_id, uploader_id, status, created_at)
SELECT @rn := @rn + 1, 'contract_attachment', 'PRIVATE', CONCAT('审批附件-', ai.appr_no, '.pdf'),
       'application/pdf', 805, '60f18fe8a1e8ecf05423f7bcbede223d41b89a93db11d47c40a664a01afdf92d',
       'seed-templates/approval_generic.pdf', 'APPR_INSTANCE', CAST(ai.id AS CHAR), 0, 'NORMAL', LEAST(ai.created_at, NOW())
FROM settings.appr_instance ai
WHERE ai.biz_type NOT IN ('contract.plan', 'contract.purchase', 'contract.sales',
                          'contract.payment', 'contract.receipt', 'finance.expense', 'finance.ar_ap')
  AND ai.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM settings.seed_104_appr_attachment_map m WHERE m.appr_id = ai.id);

INSERT IGNORE INTO settings.seed_104_appr_attachment_map (appr_id, file_id)
SELECT ai.id, f.id
FROM settings.appr_instance ai
STRAIGHT_JOIN polaris_file.file_object f ON f.owner_type = 'APPR_INSTANCE' AND f.owner_id = CAST(ai.id AS CHAR)
WHERE f.id BETWEEN 4600000000000000000 AND 4699999999999999999;

UPDATE settings.appr_instance ai
JOIN settings.seed_104_appr_attachment_map m ON m.appr_id = ai.id
SET ai.form_data = JSON_SET(COALESCE(ai.form_data, '{}'), '$.fileIds', CAST(m.file_id AS CHAR))
WHERE JSON_VALID(ai.form_data);

COMMIT;
