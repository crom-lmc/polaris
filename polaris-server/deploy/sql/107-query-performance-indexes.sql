-- 107：合同/财务查询性能优化索引
-- 背景：数据量上来后，列表按 created_at/date 排序出现 filesort，应收应付统计与黑名单/计划明细关联查询缺少索引。
-- 说明：MySQL 5.7 不支持 ADD INDEX IF NOT EXISTS，统一用 information_schema 判断后动态执行，可重复运行。
-- 执行库：任意有 information_schema 读权限的账号；脚本内均带显式库名。

-- 变更前索引快照（留存对比）
DROP TABLE IF EXISTS polaris_contract.bak_107_indexes_snapshot;
CREATE TABLE polaris_contract.bak_107_indexes_snapshot AS
SELECT TABLE_SCHEMA, TABLE_NAME, INDEX_NAME, COLUMN_NAME, SEQ_IN_INDEX
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA IN ('polaris_contract', 'polaris_finance')
ORDER BY TABLE_SCHEMA, TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX;

-- ============================ 合同域 ============================
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_header ADD KEY idx_header_created (created_at, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_header' AND INDEX_NAME = 'idx_header_created');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_header ADD KEY idx_header_org_created (org_code, created_at, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_header' AND INDEX_NAME = 'idx_header_org_created');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_purchase_plan ADD KEY idx_pp_created (created_at, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_purchase_plan' AND INDEX_NAME = 'idx_pp_created');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_purchase_plan ADD KEY idx_pp_applicant (applicant, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_purchase_plan' AND INDEX_NAME = 'idx_pp_applicant');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_payment_plan ADD KEY idx_plan_created (created_at, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_payment_plan' AND INDEX_NAME = 'idx_plan_created');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_partner ADD KEY idx_partner_created (created_at, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_partner' AND INDEX_NAME = 'idx_partner_created');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_project ADD KEY idx_project_created (created_at, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_project' AND INDEX_NAME = 'idx_project_created');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_contract.contract_partner_blacklist ADD KEY idx_blacklist_dates (partner_code, status, start_date, end_date, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_contract' AND TABLE_NAME = 'contract_partner_blacklist' AND INDEX_NAME = 'idx_blacklist_dates');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ============================ 财务域 ============================
SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_expense ADD KEY idx_fin_expense_date (date, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_expense' AND INDEX_NAME = 'idx_fin_expense_date');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_expense ADD KEY idx_fin_expense_applicant_date (applicant, date, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_expense' AND INDEX_NAME = 'idx_fin_expense_applicant_date');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_payment ADD KEY idx_fin_payment_date (org_code, status, date, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_payment' AND INDEX_NAME = 'idx_fin_payment_date');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_budget ADD KEY idx_fin_budget_year_dept (year, dept, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_budget' AND INDEX_NAME = 'idx_fin_budget_year_dept');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_budget_subject ADD KEY idx_fin_budget_subject_year_code (year, code, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_budget_subject' AND INDEX_NAME = 'idx_fin_budget_subject_year_code');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_voucher ADD KEY idx_fin_voucher_org_status_date (org_code, status, date, id, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_voucher' AND INDEX_NAME = 'idx_fin_voucher_org_status_date');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_voucher ADD KEY idx_fin_voucher_subject (subject, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_voucher' AND INDEX_NAME = 'idx_fin_voucher_subject');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_ar_ap ADD KEY idx_fin_ar_ap_plan (payment_plan_no, type, status, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_ar_ap' AND INDEX_NAME = 'idx_fin_ar_ap_plan');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
  'ALTER TABLE polaris_finance.fin_ar_ap ADD KEY idx_fin_ar_ap_stats (org_code, status, date, type, deleted)',
  'SELECT 1')
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = 'polaris_finance' AND TABLE_NAME = 'fin_ar_ap' AND INDEX_NAME = 'idx_fin_ar_ap_stats');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 复核：17 个新索引应全部存在
SELECT TABLE_SCHEMA, TABLE_NAME, INDEX_NAME, COLUMN_NAME, SEQ_IN_INDEX
FROM information_schema.STATISTICS
WHERE (TABLE_SCHEMA = 'polaris_contract' AND INDEX_NAME IN
       ('idx_header_created','idx_header_org_created','idx_pp_created','idx_pp_applicant',
        'idx_plan_created','idx_partner_created','idx_project_created','idx_blacklist_dates'))
   OR (TABLE_SCHEMA = 'polaris_finance' AND INDEX_NAME IN
       ('idx_fin_expense_date','idx_fin_expense_applicant_date','idx_fin_payment_date',
        'idx_fin_budget_year_dept','idx_fin_budget_subject_year_code','idx_fin_voucher_org_status_date',
        'idx_fin_voucher_subject','idx_fin_ar_ap_plan','idx_fin_ar_ap_stats'))
ORDER BY TABLE_SCHEMA, TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX;
