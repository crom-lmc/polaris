-- 102-fix-account-subject-name.sql
-- 会计科目统一展示名称：凭证、应收应付的历史造数把 fin_subject.code 写进了 subject，
-- 另有部分行误写归属部门名；审批快照 form_data.subject 同步沿用业务表口径。
-- 映射：编码按 fin_subject.code -> name；部门名按付款计划方向 / 应收应付类型归一为往来科目。
-- 幂等：所有 UPDATE 带条件，重跑不改变已修复数据；备份表重跑覆盖。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本。

-- ============ 0. 备份 ============
DROP TABLE IF EXISTS polaris_finance.bak_102_fin_voucher;
CREATE TABLE polaris_finance.bak_102_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher;
DROP TABLE IF EXISTS polaris_finance.bak_102_fin_ar_ap;
CREATE TABLE polaris_finance.bak_102_fin_ar_ap AS SELECT * FROM polaris_finance.fin_ar_ap;
DROP TABLE IF EXISTS settings.bak_102_appr_instance;
CREATE TABLE settings.bak_102_appr_instance AS SELECT * FROM settings.appr_instance;

-- ============ 1. 凭证：科目编码 -> 科目名称 ============
UPDATE polaris_finance.fin_voucher v
  JOIN polaris_finance.fin_subject s ON s.code = v.subject
SET v.subject = s.name
WHERE v.deleted = 0
  AND v.subject REGEXP '^[0-9]+$';

-- ============ 2. 凭证：误写部门名 -> 按来源单据方向归一 ============
UPDATE polaris_finance.fin_voucher v
SET v.subject = '供应商货款'
WHERE v.deleted = 0
  AND v.source_type = 'PAYMENT'
  AND v.source_no LIKE 'FK-%'
  AND v.subject NOT REGEXP '^[0-9]+$'
  AND v.subject NOT IN (SELECT name FROM polaris_finance.fin_subject);

UPDATE polaris_finance.fin_voucher v
SET v.subject = '销售客户款'
WHERE v.deleted = 0
  AND v.source_type = 'PAYMENT'
  AND v.source_no LIKE 'SK-%'
  AND v.subject NOT REGEXP '^[0-9]+$'
  AND v.subject NOT IN (SELECT name FROM polaris_finance.fin_subject);

-- ============ 3. 应收应付：科目编码 -> 科目名称 ============
UPDATE polaris_finance.fin_ar_ap a
  JOIN polaris_finance.fin_subject s ON s.code = a.subject
SET a.subject = s.name
WHERE a.deleted = 0
  AND a.subject REGEXP '^[0-9]+$';

-- ============ 4. 应收应付：误写部门名 -> 按单据类型归一 ============
UPDATE polaris_finance.fin_ar_ap a
SET a.subject = '销售客户款'
WHERE a.deleted = 0
  AND a.type = 'AR'
  AND a.subject NOT REGEXP '^[0-9]+$'
  AND a.subject NOT IN (SELECT name FROM polaris_finance.fin_subject);

UPDATE polaris_finance.fin_ar_ap a
SET a.subject = '供应商货款'
WHERE a.deleted = 0
  AND a.type = 'AP'
  AND a.subject NOT REGEXP '^[0-9]+$'
  AND a.subject NOT IN (SELECT name FROM polaris_finance.fin_subject);

-- ============ 5. 审批快照：form_data.subject 与业务单据一致 ============
UPDATE settings.appr_instance i
  JOIN polaris_finance.fin_ar_ap a ON a.id = i.biz_id
SET i.form_data = JSON_SET(i.form_data, '$.subject', a.subject)
WHERE i.deleted = 0
  AND i.biz_type = 'finance.ar_ap'
  AND JSON_VALID(i.form_data) = 1
  AND JSON_CONTAINS_PATH(i.form_data, 'one', '$.subject') = 1
  AND JSON_UNQUOTE(JSON_EXTRACT(i.form_data, '$.subject')) <> a.subject;
