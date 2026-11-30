-- 100-complete-pre2026-flow.sql
-- 2026 年以前（2022-2025）合同+财务全链路闭环：不是改状态，而是补齐缺失的下游单据。
-- 覆盖：采购计划转合同、合同清单签收、验收、付款节点、收付款计划、应收应付、凭证、付款单、审批快照。
-- 口径：历史数据统一走完并落在成功终态：CONVERTED / COMPLETED / POSTED / PAID / APPROVED。
-- 幂等：所有新增使用固定 ID（3000000000000xxxxxxx）+ INSERT IGNORE；更新均带状态条件，可重复执行。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本。

SET SESSION group_concat_max_len = 1000000;

-- ============ 0. 备份（重跑会覆盖备份表） ============
DROP TABLE IF EXISTS polaris_contract.bak_100_contract_purchase_plan;
CREATE TABLE polaris_contract.bak_100_contract_purchase_plan AS SELECT * FROM polaris_contract.contract_purchase_plan;
DROP TABLE IF EXISTS polaris_contract.bak_100_contract_header;
CREATE TABLE polaris_contract.bak_100_contract_header AS SELECT * FROM polaris_contract.contract_header;
DROP TABLE IF EXISTS polaris_contract.bak_100_contract_item;
CREATE TABLE polaris_contract.bak_100_contract_item AS SELECT * FROM polaris_contract.contract_item;
DROP TABLE IF EXISTS polaris_contract.bak_100_contract_payment_term;
CREATE TABLE polaris_contract.bak_100_contract_payment_term AS SELECT * FROM polaris_contract.contract_payment_term;
DROP TABLE IF EXISTS polaris_contract.bak_100_contract_sign;
CREATE TABLE polaris_contract.bak_100_contract_sign AS SELECT * FROM polaris_contract.contract_sign;
DROP TABLE IF EXISTS polaris_contract.bak_100_contract_acceptance;
CREATE TABLE polaris_contract.bak_100_contract_acceptance AS SELECT * FROM polaris_contract.contract_acceptance;
DROP TABLE IF EXISTS polaris_contract.bak_100_contract_payment_plan;
CREATE TABLE polaris_contract.bak_100_contract_payment_plan AS SELECT * FROM polaris_contract.contract_payment_plan;
DROP TABLE IF EXISTS polaris_finance.bak_100_fin_ar_ap;
CREATE TABLE polaris_finance.bak_100_fin_ar_ap AS SELECT * FROM polaris_finance.fin_ar_ap;
DROP TABLE IF EXISTS polaris_finance.bak_100_fin_voucher;
CREATE TABLE polaris_finance.bak_100_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher;
DROP TABLE IF EXISTS polaris_finance.bak_100_fin_payment;
CREATE TABLE polaris_finance.bak_100_fin_payment AS SELECT * FROM polaris_finance.fin_payment;
DROP TABLE IF EXISTS settings.bak_100_appr_instance;
CREATE TABLE settings.bak_100_appr_instance AS SELECT * FROM settings.appr_instance;
DROP TABLE IF EXISTS settings.bak_100_appr_task;
CREATE TABLE settings.bak_100_appr_task AS SELECT * FROM settings.appr_task;

-- ============ 1. 46 张未转合同的采购计划补建采购合同 ============
INSERT IGNORE INTO polaris_contract.contract_header
 (`id`,`no`,`type`,`name`,`partner_code`,`project_no`,`dept`,`owner`,`signed_date`,`effective_date`,`end_date`,`warranty_due_date`,
  `status`,`payment_terms`,`subject`,`note`,`budget_subject`,`contract_source`,`plan_no`,`org_code`,`file_ids`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000000000000 + CAST(x.rn AS UNSIGNED),
       CONCAT('HT-CG-', YEAR(x.plan_date), '-', LPAD(900000 + x.rn, 6, '0')),
       'PURCHASE',
       REPLACE(x.title, '采购计划', '采购合同'),
       CONCAT('GYS-2026-', LPAD(MOD(x.rn - 1, 5) + 1, 6, '0')),
       CONCAT('PRJ-', YEAR(x.plan_date), '-', LPAD(101 + MOD(x.rn - 1, 6), 6, '0')),
       x.dept, x.applicant, x.plan_date, x.plan_date,
       DATE_ADD(x.plan_date, INTERVAL 1 YEAR),
       DATE_ADD(x.plan_date, INTERVAL 18 MONTH),
       'COMPLETED', '', '1403',
       CONCAT('历史流程闭环自动补建（来源：', x.no, '）'),
       x.budget_subject, 'FROM_PLAN', x.no, x.org_code, '',
       CONCAT(x.plan_date, ' 10:00:00'), CONCAT(x.plan_date, ' 10:00:00'), 0
FROM (
  SELECT p.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT p0.* FROM polaris_contract.contract_purchase_plan p0
     WHERE p0.deleted = 0 AND p0.plan_date < '2026-01-01'
       AND (p0.contract_no IS NULL OR p0.contract_no = '')
     ORDER BY p0.id
  ) p
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 回填计划上的合同号并转为终态
UPDATE polaris_contract.contract_purchase_plan p
JOIN polaris_contract.contract_header h ON h.plan_no = p.no AND h.deleted = 0 AND h.id BETWEEN 3000000000000000001 AND 3000000000000000099
SET p.contract_no = h.no, p.status = 'CONVERTED'
WHERE p.deleted = 0 AND p.plan_date < '2026-01-01'
  AND (p.contract_no IS NULL OR p.contract_no = '' OR p.status <> 'CONVERTED');

-- ============ 2. 新补合同按采购计划明细生成合同清单 ============
INSERT IGNORE INTO polaris_contract.contract_item
 (`id`,`contract_no`,`line_no`,`material_code`,`material_name`,`spec`,`unit`,`qty`,`price`,`amount`,`signed_qty`,`delivered_qty`,`remark`,`org_code`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000001000000 + CAST(x.rn AS UNSIGNED),
       x.contract_no, x.line_no, x.material_code, x.material_name, x.spec, x.unit,
       x.qty, x.price, x.amount, x.qty, x.qty,
       CONCAT('由采购计划 ', x.plan_no, ' 转入（历史流程闭环补建）'), x.org_code,
       x.created_at, x.created_at, 0
FROM (
  SELECT s.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT pi.plan_no, p.contract_no,
           @line := IF(@prev = pi.plan_no, @line + 1, 1) AS line_no,
           @prev := pi.plan_no AS prev_plan,
           pi.material_code, pi.material_name, pi.spec, pi.unit, pi.qty, pi.price, pi.amount,
           p.org_code, CONCAT(p.plan_date, ' 10:00:00') AS created_at
    FROM polaris_contract.contract_purchase_plan_item pi
    JOIN polaris_contract.contract_purchase_plan p ON p.no = pi.plan_no AND p.deleted = 0
    JOIN polaris_contract.contract_header h ON h.no = p.contract_no AND h.deleted = 0
      AND h.id BETWEEN 3000000000000000001 AND 3000000000000000099
    CROSS JOIN (SELECT @line := 0, @prev := NULL) init
    WHERE pi.deleted = 0
    ORDER BY pi.plan_no, pi.id
  ) s
  CROSS JOIN (SELECT @rn := 0) init2
) x;

-- ============ 3. 缺失付款节点补齐（30 张老合同 + 46 张新合同） ============
INSERT IGNORE INTO polaris_contract.contract_payment_term
 (`id`,`contract_no`,`stage`,`ratio`,`amount`,`due_date`,`remark`,`org_code`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000002000000 + CAST(x.rn AS UNSIGNED),
       x.no, x.stage, x.ratio,
       ROUND(x.contract_amount * x.ratio / 100, 2),
       CASE x.stage
         WHEN 'PREPAY' THEN x.signed_date
         WHEN 'GOODS' THEN DATE_ADD(x.signed_date, INTERVAL 3 MONTH)
         WHEN 'ACCEPT' THEN DATE_ADD(x.signed_date, INTERVAL 6 MONTH)
         ELSE COALESCE(x.warranty_due_date, DATE_ADD(x.end_date, INTERVAL 6 MONTH), DATE_ADD(x.signed_date, INTERVAL 18 MONTH))
       END,
       CONCAT(x.stage, '阶段款项（历史流程闭环补建）'), x.org_code,
       CONCAT(x.signed_date, ' 10:00:00'), CONCAT(x.signed_date, ' 10:00:00'), 0
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT h.no, h.signed_date, h.end_date, h.warranty_due_date, h.org_code,
           s.stage, s.ratio,
           COALESCE((SELECT SUM(i.amount) FROM polaris_contract.contract_item i WHERE i.deleted = 0 AND i.contract_no = h.no), 0) AS contract_amount
    FROM polaris_contract.contract_header h
    JOIN (SELECT 'PREPAY' stage, 30 ratio UNION ALL SELECT 'GOODS',30 UNION ALL SELECT 'ACCEPT',30 UNION ALL SELECT 'WARRANTY',10) s
    WHERE h.deleted = 0 AND h.signed_date < '2026-01-01'
      AND NOT EXISTS (SELECT 1 FROM polaris_contract.contract_payment_term t WHERE t.deleted = 0 AND t.contract_no = h.no)
    ORDER BY h.id, s.stage
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- ============ 4. 签收、验收：按清单行补齐 ============
-- 4.1 签收单：每个清单行一张，先签收后验收
INSERT IGNORE INTO polaris_contract.contract_sign
 (`id`,`no`,`contract_no`,`item_id`,`material_code`,`qty`,`date`,`signer`,`remark`,`status`,`org_code`,`file_ids`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000003000000 + CAST(x.rn AS UNSIGNED),
       CONCAT('QS-', YEAR(x.signed_date), '-', LPAD(900000 + x.rn, 6, '0')),
       x.contract_no, x.item_id, x.material_code, x.qty,
       LEAST(DATE_ADD(x.signed_date, INTERVAL 15 DAY), COALESCE(x.end_date, DATE_ADD(x.signed_date, INTERVAL 1 YEAR))),
       COALESCE(NULLIF(x.owner, ''), '王浩然'), '历史流程闭环自动签收', 'POSTED', x.org_code, '',
       CONCAT(x.signed_date, ' 10:00:00'), CONCAT(x.signed_date, ' 10:00:00'), 0
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT i.id item_id, i.contract_no, i.material_code, i.qty,
           h.signed_date, h.end_date, h.owner, i.org_code
    FROM polaris_contract.contract_item i
    JOIN polaris_contract.contract_header h ON h.no = i.contract_no AND h.deleted = 0
    WHERE i.deleted = 0 AND h.signed_date < '2026-01-01'
      AND NOT EXISTS (SELECT 1 FROM polaris_contract.contract_sign s WHERE s.deleted = 0 AND s.item_id = i.id)
    ORDER BY i.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 4.2 清单行签收量补齐
UPDATE polaris_contract.contract_item i
JOIN polaris_contract.contract_header h ON h.no = i.contract_no AND h.deleted = 0
SET i.signed_qty = i.qty
WHERE i.deleted = 0 AND h.signed_date < '2026-01-01' AND i.signed_qty < i.qty;

-- 4.3 验收单：每个清单行一张，采购「合格」/ 销售「通过」
INSERT IGNORE INTO polaris_contract.contract_acceptance
 (`id`,`no`,`contract_no`,`item_id`,`material_code`,`qty`,`date`,`result`,`status`,`voucher_no`,`org_code`,`file_ids`,`created_at`,`updated_at`,`deleted`,`customer_no`,`ar_no`,`ar_error`)
SELECT 3000000000004000000 + CAST(x.rn AS UNSIGNED),
       CONCAT('JD-', YEAR(x.signed_date), '-', LPAD(900000 + x.rn, 6, '0')),
       x.contract_no, CAST(x.item_id AS CHAR), x.material_code, x.qty,
       LEAST(DATE_ADD(x.signed_date, INTERVAL 30 DAY), COALESCE(x.end_date, DATE_ADD(x.signed_date, INTERVAL 1 YEAR))),
       CASE WHEN x.type = 'SALES' THEN '通过' ELSE '合格' END,
       'POSTED', '', x.org_code, '',
       CONCAT(x.signed_date, ' 10:00:00'), CONCAT(x.signed_date, ' 10:00:00'), 0,
       CASE WHEN x.type = 'SALES' THEN x.partner_code ELSE '' END, '', ''
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT i.id item_id, i.contract_no, i.material_code, i.qty, i.org_code,
           h.type, h.partner_code, h.signed_date, h.end_date
    FROM polaris_contract.contract_item i
    JOIN polaris_contract.contract_header h ON h.no = i.contract_no AND h.deleted = 0
    WHERE i.deleted = 0 AND h.signed_date < '2026-01-01'
      AND NOT EXISTS (
        SELECT 1 FROM polaris_contract.contract_acceptance a
         WHERE a.deleted = 0 AND a.contract_no = h.no AND a.material_code = i.material_code AND a.qty = i.qty
      )
    ORDER BY i.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 4.4 存量验收单统一终态与结果口径
UPDATE polaris_contract.contract_acceptance a
JOIN polaris_contract.contract_header h ON h.no = a.contract_no AND h.deleted = 0
SET a.status = 'POSTED',
    a.result = CASE WHEN h.type = 'SALES' THEN '通过' ELSE '合格' END
WHERE a.deleted = 0 AND h.signed_date < '2026-01-01'
  AND (a.status <> 'POSTED' OR a.result NOT IN ('合格','通过','PASS','OK'));

-- 4.5 清单行交付量补齐
UPDATE polaris_contract.contract_item i
JOIN polaris_contract.contract_header h ON h.no = i.contract_no AND h.deleted = 0
SET i.delivered_qty = i.qty
WHERE i.deleted = 0 AND h.signed_date < '2026-01-01' AND i.delivered_qty < i.qty;

-- ============ 5. 新补合同按付款节点生成收付款计划 ============
INSERT IGNORE INTO polaris_contract.contract_payment_plan
 (`id`,`no`,`contract_no`,`direction`,`stage`,`due_date`,`amount`,`settled_amount`,`summary`,`source_doc_no`,`voucher_no`,
  `status`,`org_code`,`file_ids`,`created_at`,`updated_at`,`deleted`,`term_id`,`item_ids`)
SELECT 3000000000004500000 + CAST(x.rn AS UNSIGNED),
       CONCAT(CASE WHEN x.type = 'SALES' THEN 'SK-' ELSE 'FK-' END, YEAR(x.signed_date), '-', LPAD(900000 + x.rn, 6, '0')),
       x.contract_no, CASE WHEN x.type = 'SALES' THEN 'SALES' ELSE 'PURCHASE' END,
       x.stage, x.due_date, x.amount, x.amount,
       CONCAT(x.stage, '阶段款项（', x.contract_no, '）'),
       COALESCE(NULLIF(x.plan_no, ''), x.contract_no), '', 'PAID', x.org_code, '',
       CONCAT(x.signed_date, ' 10:00:00'), CONCAT(x.signed_date, ' 10:00:00'), 0, x.term_id,
       (SELECT GROUP_CONCAT(i.id) FROM polaris_contract.contract_item i WHERE i.deleted = 0 AND i.contract_no = x.contract_no)
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT h.no contract_no, h.type, h.signed_date, h.plan_no, h.org_code,
           t.id term_id, t.stage, t.due_date, t.amount
    FROM polaris_contract.contract_header h
    JOIN polaris_contract.contract_payment_term t ON t.deleted = 0 AND t.contract_no = h.no
    WHERE h.deleted = 0 AND h.signed_date < '2026-01-01'
      AND h.id BETWEEN 3000000000000000001 AND 3000000000000000099
      AND NOT EXISTS (SELECT 1 FROM polaris_contract.contract_payment_plan p WHERE p.deleted = 0 AND p.contract_no = h.no)
    ORDER BY h.id, t.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 全部历史收付款计划已审批待付/已付统一为已付
UPDATE polaris_contract.contract_payment_plan pp
JOIN polaris_contract.contract_header h ON h.no = pp.contract_no AND h.deleted = 0
SET pp.status = 'PAID',
    pp.settled_amount = pp.amount,
    pp.org_code = COALESCE(NULLIF(pp.org_code, ''), h.org_code),
    pp.source_doc_no = COALESCE(NULLIF(pp.source_doc_no, ''), NULLIF(h.plan_no, ''), h.no),
    pp.summary = COALESCE(NULLIF(pp.summary, ''), CONCAT(pp.stage, '阶段款项（', h.no, '）'))
WHERE pp.deleted = 0 AND h.signed_date < '2026-01-01'
  AND (pp.status <> 'PAID' OR pp.settled_amount <> pp.amount);

-- ============ 6. 收付款计划补建应收应付单 ============
INSERT IGNORE INTO polaris_finance.fin_ar_ap
 (`id`,`no`,`party`,`type`,`amount`,`contract_no`,`payment_plan_no`,`voucher_no`,`status`,`date`,`subject`,`summary`,`file_ids`,
  `payment_stage`,`invoice_no`,`invoice_type`,`credit_days`,`due_date`,`creator`,`dept`,`written_off_amount`,`org_code`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000005000000 + CAST(x.rn AS UNSIGNED),
       CONCAT(CASE WHEN x.direction = 'SALES' THEN 'YS-' ELSE 'YF-' END, YEAR(x.due_date), '-', LPAD(900000 + x.rn, 6, '0')),
       COALESCE(NULLIF(x.partner_name, ''), x.partner_code),
       CASE WHEN x.direction = 'SALES' THEN 'AR' ELSE 'AP' END,
       x.amount, x.contract_no, x.plan_no,
       CONCAT('PZ-', YEAR(x.due_date), '-', LPAD(900000 + x.rn, 6, '0')),
       'PAID', x.due_date, COALESCE(NULLIF(x.subject, ''), '1403'),
       CONCAT(x.contract_no, '合同', x.stage, '阶段', CASE WHEN x.direction = 'SALES' THEN '应收' ELSE '应付' END),
       '', x.stage,
       CONCAT('FP-', CASE WHEN x.direction = 'SALES' THEN 'YS-' ELSE 'YF-' END, YEAR(x.due_date), '-', LPAD(900000 + x.rn, 6, '0')),
       'VAT_NORMAL', 30, DATE_ADD(x.due_date, INTERVAL 30 DAY),
       COALESCE(NULLIF(x.owner, ''), '王浩然'), x.dept, x.amount, x.org_code,
       CONCAT(x.due_date, ' 10:00:00'), CONCAT(x.due_date, ' 10:00:00'), 0
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT pp.no plan_no, pp.contract_no, pp.direction, pp.stage, pp.due_date, pp.amount, pp.org_code,
           h.partner_code, h.subject, h.owner, h.dept, p.name partner_name
    FROM polaris_contract.contract_payment_plan pp
    JOIN polaris_contract.contract_header h ON h.no = pp.contract_no AND h.deleted = 0
    LEFT JOIN polaris_contract.contract_partner p ON p.code = h.partner_code AND p.deleted = 0
    WHERE pp.deleted = 0 AND h.signed_date < '2026-01-01'
      AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_ar_ap a WHERE a.deleted = 0 AND a.payment_plan_no = pp.no)
    ORDER BY pp.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 存量应收应付核销完成
UPDATE polaris_finance.fin_ar_ap a
SET a.status = 'PAID', a.written_off_amount = a.amount
WHERE a.deleted = 0 AND a.date < '2026-01-01'
  AND (a.status <> 'PAID' OR a.written_off_amount <> a.amount);

-- ============ 7. 应收应付补建凭证 ============
INSERT IGNORE INTO polaris_finance.fin_voucher
 (`id`,`no`,`voucher_type`,`source_type`,`source_no`,`summary`,`subject`,`amount`,`status`,`date`,
  `creator`,`reviewer`,`poster`,`dept`,`contract_no`,`file_ids`,`org_code`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000006000000 + CAST(x.rn AS UNSIGNED),
       x.voucher_no,
       CASE WHEN x.type = 'AR' THEN 'SK' ELSE 'FK' END,
       x.type, x.no, x.summary, x.subject, x.amount, 'POSTED', x.date,
       COALESCE(NULLIF(x.creator, ''), '王浩然'), '曹颖', '崔雪梅', x.dept, x.contract_no, '',
       x.org_code, CONCAT(x.date, ' 10:00:00'), CONCAT(x.date, ' 10:00:00'), 0
FROM (
  SELECT a.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT v.* FROM polaris_finance.fin_ar_ap v
     WHERE v.deleted = 0 AND v.date < '2026-01-01' AND v.id BETWEEN 3000000000005000001 AND 3000000000005009999
     ORDER BY v.id
  ) a
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 存量凭证审核中统一过账
UPDATE polaris_finance.fin_voucher v
SET v.status = 'POSTED'
WHERE v.deleted = 0 AND v.date < '2026-01-01' AND v.status <> 'POSTED';

-- ============ 8. 收付款计划补建付款单 ============
INSERT IGNORE INTO polaris_finance.fin_payment
 (`id`,`no`,`contract_no`,`party`,`stage`,`amount`,`summary`,`due_date`,`source_doc_no`,`voucher_no`,`settle_method`,
  `status`,`date`,`org_code`,`file_ids`,`created_at`,`updated_at`,`deleted`)
SELECT 3000000000007000000 + CAST(x.rn AS UNSIGNED),
       CONCAT('FKX-', YEAR(x.due_date), '-', LPAD(900000 + x.rn, 6, '0')),
       x.contract_no, COALESCE(NULLIF(x.partner_name, ''), x.partner_code), x.stage, x.amount,
       CONCAT(x.contract_no, '合同', x.stage, '阶段付款'), x.due_date, x.plan_no, x.voucher_no,
       'TRANSFER', 'PAID', x.due_date, x.org_code, '',
       CONCAT(x.due_date, ' 10:00:00'), CONCAT(x.due_date, ' 10:00:00'), 0
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT pp.no plan_no, pp.contract_no, pp.stage, pp.amount, pp.due_date, pp.org_code,
           pp.voucher_no, h.partner_code, p.name partner_name
    FROM polaris_contract.contract_payment_plan pp
    JOIN polaris_contract.contract_header h ON h.no = pp.contract_no AND h.deleted = 0
    LEFT JOIN polaris_contract.contract_partner p ON p.code = h.partner_code AND p.deleted = 0
    WHERE pp.deleted = 0 AND h.signed_date < '2026-01-01'
      AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_payment f WHERE f.deleted = 0 AND f.source_doc_no = pp.no)
    ORDER BY pp.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

UPDATE polaris_finance.fin_payment f
SET f.status = 'PAID'
WHERE f.deleted = 0 AND f.date < '2026-01-01' AND f.status <> 'PAID';

-- 付款计划凭证号回写
UPDATE polaris_contract.contract_payment_plan pp
JOIN polaris_finance.fin_ar_ap a ON a.deleted = 0 AND a.payment_plan_no = pp.no
SET pp.voucher_no = a.voucher_no
WHERE pp.deleted = 0 AND pp.due_date < '2026-01-01'
  AND (pp.voucher_no IS NULL OR pp.voucher_no <> a.voucher_no);

-- ============ 9. 审批实例：在途转通过并同步业务终态快照 ============
UPDATE settings.appr_instance
SET status = 1,
    current_step = total_step,
    callback_status = 2,
    finished_at = COALESCE(finished_at, updated_at)
WHERE deleted = 0 AND created_at < '2026-01-01' AND status = 0;

UPDATE settings.appr_task t
JOIN settings.appr_instance a ON a.id = t.instance_id
SET t.status = 1, t.acted_at = COALESCE(t.acted_at, a.finished_at, a.updated_at)
WHERE a.deleted = 0 AND a.created_at < '2026-01-01' AND t.status = 0;

-- 采购计划快照
UPDATE settings.appr_instance a
JOIN polaris_contract.contract_purchase_plan p ON a.biz_type = 'contract.plan' AND a.biz_id = CAST(p.id AS CHAR)
SET a.form_data = JSON_SET(a.form_data,
      '$.status', p.status,
      '$.contract_purchase_plan.status', p.status,
      '$.contract_purchase_plan.contract_no', p.contract_no)
WHERE a.deleted = 0 AND p.deleted = 0 AND p.plan_date < '2026-01-01';

-- 合同快照：状态 + 清单签收/交付数量
UPDATE settings.appr_instance a
JOIN polaris_contract.contract_header h
  ON a.biz_type IN ('contract.purchase','contract.sales') AND a.biz_id = CAST(h.id AS CHAR)
SET a.form_data = JSON_SET(a.form_data,
      '$.status', 'COMPLETED',
      '$.contract_header.status', 'COMPLETED',
      '$.contract_item',
      JSON_EXTRACT(CONCAT('[', COALESCE((
        SELECT GROUP_CONCAT(JSON_OBJECT(
                 'line_no', i.line_no, 'material_code', i.material_code, 'material_name', i.material_name,
                 'spec', i.spec, 'unit', i.unit, 'qty', i.qty, 'price', i.price, 'amount', i.amount,
                 'signed_qty', i.signed_qty, 'delivered_qty', i.delivered_qty) SEPARATOR ',')
          FROM polaris_contract.contract_item i WHERE i.deleted = 0 AND i.contract_no = h.no), ''), ']'), '$'))
WHERE a.deleted = 0 AND h.deleted = 0 AND h.signed_date < '2026-01-01';

-- 收付款计划快照
UPDATE settings.appr_instance a
JOIN polaris_contract.contract_payment_plan pp
  ON a.biz_no = pp.no AND a.biz_type IN ('contract.payment','contract.receipt')
SET a.form_data = JSON_SET(a.form_data,
      '$.status', pp.status,
      '$.contract_payment_plan.status', pp.status,
      '$.contract_payment_plan.settled_amount', pp.settled_amount,
      '$.contract_payment_plan.voucher_no', pp.voucher_no)
WHERE a.deleted = 0 AND pp.deleted = 0 AND pp.due_date < '2026-01-01';

-- 应收应付快照
UPDATE settings.appr_instance a
JOIN polaris_finance.fin_ar_ap x ON a.biz_type = 'finance.ar_ap' AND a.biz_id = CAST(x.id AS CHAR)
SET a.form_data = JSON_SET(a.form_data,
      '$.status', x.status,
      '$.written_off_amount', x.written_off_amount,
      '$.voucherNo', x.voucher_no)
WHERE a.deleted = 0 AND x.deleted = 0 AND x.date < '2026-01-01';

-- ============ 10. 新补单据补建审批实例 ============
-- 10.1 新补采购合同审批
INSERT IGNORE INTO settings.appr_instance
 (`id`,`template_id`,`template_code`,`template_version`,`biz_type`,`biz_name`,`biz_id`,`subject_id`,`biz_id_kind`,`biz_no`,
  `appr_no`,`title`,`applicant_id`,`applicant_name`,`status`,`current_step`,`total_step`,`callback_status`,`callback_url`,
  `form_data`,`snapshot`,`page_version`,`table_bindings`,`deleted`,`created_at`,`updated_at`,`urge_count`,`last_urge_at`,`finished_at`)
SELECT 3000000000008000000 + CAST(x.rn AS UNSIGNED),
       9020, 'contract_purchase_default', 1, 'contract.purchase', '采购合同', CAST(x.id AS CHAR), NULL, 'DOC', x.no,
       CONCAT('SP-', DATE_FORMAT(x.signed_date, '%Y%m%d'), '-', LPAD(900000 + x.rn, 6, '0')),
       CONCAT('采购合同 · ', x.no), 2119703016825098241, '王浩然', 1, 2, 2, 2, '/internal/contract/approval-callback',
       JSON_OBJECT(
         'bizNo', x.no, 'no', x.no, 'bizType', 'contract.purchase', 'applicant', '王浩然',
         'status', 'COMPLETED', 'orgPath', x.org_code, 'source', '100-历史流程闭环',
         'contract_header.no', x.no, 'contract_header.name', x.name, 'contract_header.type', x.type,
         'contract_header.dept', x.dept, 'contract_header.project_no', x.project_no,
         'contract_header.partner_code', x.partner_code, 'contract_header.signed_date', x.signed_date,
         'contract_header.effective_date', x.effective_date, 'contract_header.end_date', x.end_date,
         'contract_header.warranty_due_date', x.warranty_due_date, 'contract_header.note', x.note,
         'contract_header.contract_source', x.contract_source, 'contract_header.plan_no', x.plan_no,
         'contract_header.status', 'COMPLETED',
         'contract_item', JSON_EXTRACT(CONCAT('[', COALESCE((
           SELECT GROUP_CONCAT(JSON_OBJECT(
                    'line_no', i.line_no, 'material_code', i.material_code, 'material_name', i.material_name,
                    'spec', i.spec, 'unit', i.unit, 'qty', i.qty, 'price', i.price, 'amount', i.amount,
                    'signed_qty', i.signed_qty, 'delivered_qty', i.delivered_qty) SEPARATOR ',')
             FROM polaris_contract.contract_item i WHERE i.deleted = 0 AND i.contract_no = x.no), ''), ']'), '$')
       ),
       (SELECT s.snapshot FROM settings.appr_instance s WHERE s.deleted = 0 AND s.biz_type = 'contract.purchase' ORDER BY s.id LIMIT 1),
       1, NULL, 0, CONCAT(x.signed_date, ' 10:00:00'), CONCAT(x.signed_date, ' 10:00:00'), 0, NULL, CONCAT(x.signed_date, ' 10:00:00')
FROM (
  SELECT h.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT h0.* FROM polaris_contract.contract_header h0
     WHERE h0.deleted = 0 AND h0.signed_date < '2026-01-01'
       AND h0.id BETWEEN 3000000000000000001 AND 3000000000000000099
     ORDER BY h0.id
  ) h
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 10.2 新补收付款计划审批（含存量缺审批的 12 张）
INSERT IGNORE INTO settings.appr_instance
 (`id`,`template_id`,`template_code`,`template_version`,`biz_type`,`biz_name`,`biz_id`,`subject_id`,`biz_id_kind`,`biz_no`,
  `appr_no`,`title`,`applicant_id`,`applicant_name`,`status`,`current_step`,`total_step`,`callback_status`,`callback_url`,
  `form_data`,`snapshot`,`page_version`,`table_bindings`,`deleted`,`created_at`,`updated_at`,`urge_count`,`last_urge_at`,`finished_at`)
SELECT 3000000000008200000 + CAST(x.rn AS UNSIGNED),
       CASE WHEN x.direction = 'SALES' THEN 9027 ELSE 9022 END,
       CASE WHEN x.direction = 'SALES' THEN 'contract_receipt_default' ELSE 'contract_payment_default' END,
       1,
       CASE WHEN x.direction = 'SALES' THEN 'contract.receipt' ELSE 'contract.payment' END,
       CASE WHEN x.direction = 'SALES' THEN '收款计划' ELSE '付款计划' END,
       CAST(x.pp_id AS CHAR), NULL, 'DOC', x.no,
       CONCAT('SP-', DATE_FORMAT(x.due_date, '%Y%m%d'), '-', LPAD(900000 + x.rn, 6, '0')),
       CONCAT(CASE WHEN x.direction = 'SALES' THEN '收款计划 · ' ELSE '付款计划 · ' END, x.no),
       2119703016825098241, '王浩然', 1, 2, 2, 2, '/internal/contract/approval-callback',
       JSON_OBJECT(
         'bizNo', x.no, 'no', x.no,
         'bizType', CASE WHEN x.direction = 'SALES' THEN 'contract.receipt' ELSE 'contract.payment' END,
         'applicant', '王浩然', 'status', 'PAID', 'orgPath', x.org_code, 'source', '100-历史流程闭环',
         'contract_payment_plan.no', x.no, 'contract_payment_plan.contract_no', x.contract_no,
         'contractName', x.contract_name, 'contract_payment_plan.stage', x.stage,
         'contract_payment_plan.amount', x.amount, 'contract_payment_plan.settled_amount', x.settled_amount,
         'contract_payment_plan.due_date', x.due_date, 'contract_payment_plan.status', 'PAID',
         'contract_payment_plan.summary', x.summary, 'contract_payment_plan.source_doc_no', x.source_doc_no,
         'contract_payment_plan.voucher_no', x.voucher_no
       ),
       (SELECT s.snapshot FROM settings.appr_instance s WHERE s.deleted = 0 AND s.biz_type = CASE WHEN x.direction = 'SALES' THEN 'contract.receipt' ELSE 'contract.payment' END ORDER BY s.id LIMIT 1),
       1, NULL, 0, CONCAT(x.due_date, ' 10:00:00'), CONCAT(x.due_date, ' 10:00:00'), 0, NULL, CONCAT(x.due_date, ' 10:00:00')
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT pp.id pp_id, pp.no, pp.contract_no, pp.direction, pp.stage, pp.due_date, pp.amount,
           pp.settled_amount, pp.summary, pp.source_doc_no, pp.voucher_no, pp.org_code, h.name contract_name
    FROM polaris_contract.contract_payment_plan pp
    JOIN polaris_contract.contract_header h ON h.no = pp.contract_no AND h.deleted = 0
    WHERE pp.deleted = 0 AND h.signed_date < '2026-01-01'
      AND NOT EXISTS (
        SELECT 1 FROM settings.appr_instance a
         WHERE a.deleted = 0 AND a.biz_no = pp.no AND a.biz_type IN ('contract.payment','contract.receipt')
      )
    ORDER BY pp.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- 10.3 新补应收应付审批
INSERT IGNORE INTO settings.appr_instance
 (`id`,`template_id`,`template_code`,`template_version`,`biz_type`,`biz_name`,`biz_id`,`subject_id`,`biz_id_kind`,`biz_no`,
  `appr_no`,`title`,`applicant_id`,`applicant_name`,`status`,`current_step`,`total_step`,`callback_status`,`callback_url`,
  `form_data`,`snapshot`,`page_version`,`table_bindings`,`deleted`,`created_at`,`updated_at`,`urge_count`,`last_urge_at`,`finished_at`)
SELECT 3000000000008400000 + CAST(x.rn AS UNSIGNED),
       9029, 'finance_ar_ap_default', 1, 'finance.ar_ap', '应收应付', CAST(x.id AS CHAR), NULL, 'DOC', x.no,
       CONCAT('SP-', DATE_FORMAT(x.date, '%Y%m%d'), '-', LPAD(900000 + x.rn, 6, '0')),
       CONCAT('应收应付 · ', x.no), 2119703016825098241, '王浩然', 1, 2, 2, 2, '/internal/contract/approval-callback',
       JSON_OBJECT(
         'bizNo', x.no, 'no', x.no, 'bizType', 'finance.ar_ap', 'applicant', '王浩然',
         'dept', x.dept, 'status', 'PAID', 'orgPath', x.org_code, 'source', '100-历史流程闭环',
         'party', x.party, 'type', x.type, 'amount', x.amount, 'contractNo', x.contract_no,
         'paymentPlanNo', x.payment_plan_no, 'voucherNo', x.voucher_no, 'subject', x.subject,
         'summary', x.summary, 'invoiceNo', x.invoice_no, 'invoiceType', x.invoice_type,
         'creditDays', x.credit_days, 'dueDate', x.due_date, 'date', x.date,
         'submitter', x.creator, 'fileIds', x.file_ids, 'written_off_amount', x.written_off_amount
       ),
       (SELECT s.snapshot FROM settings.appr_instance s WHERE s.deleted = 0 AND s.biz_type = 'finance.ar_ap' ORDER BY s.id LIMIT 1),
       1, NULL, 0, CONCAT(x.date, ' 10:00:00'), CONCAT(x.date, ' 10:00:00'), 0, NULL, CONCAT(x.date, ' 10:00:00')
FROM (
  SELECT y.*, @rn := @rn + 1 AS rn
  FROM (
    SELECT a.* FROM polaris_finance.fin_ar_ap a
     WHERE a.deleted = 0 AND a.date < '2026-01-01' AND a.id BETWEEN 3000000000005000001 AND 3000000000005009999
     ORDER BY a.id
  ) y
  CROSS JOIN (SELECT @rn := 0) init
) x;

-- ============ 11. 终态收敛 ============
UPDATE polaris_contract.contract_purchase_plan
SET status = 'CONVERTED'
WHERE deleted = 0 AND plan_date < '2026-01-01' AND status <> 'CONVERTED';

UPDATE polaris_contract.contract_header
SET status = 'COMPLETED'
WHERE deleted = 0 AND signed_date < '2026-01-01' AND status <> 'COMPLETED';

-- 单号流水抬到补建区间，避免后续手工建单撞号
UPDATE settings.cfg_code_rule
SET last_no = 900000, updated_at = NOW()
WHERE deleted = 0 AND id IN (11301,11409,11410,11414,11417,11418,11419,11404,11405,11407);

-- ============ 12. 复核：以下结果应全部为 0 ============
SELECT 'PLAN_NOT_CONVERTED' chk, COUNT(*) n FROM polaris_contract.contract_purchase_plan WHERE deleted=0 AND plan_date<'2026-01-01' AND status<>'CONVERTED'
UNION ALL SELECT 'PLAN_NO_CONTRACT', COUNT(*) FROM polaris_contract.contract_purchase_plan WHERE deleted=0 AND plan_date<'2026-01-01' AND (contract_no IS NULL OR contract_no='')
UNION ALL SELECT 'CONTRACT_NOT_COMPLETED', COUNT(*) FROM polaris_contract.contract_header WHERE deleted=0 AND signed_date<'2026-01-01' AND status<>'COMPLETED'
UNION ALL SELECT 'CONTRACT_NO_TERMS', COUNT(*) FROM polaris_contract.contract_header h WHERE h.deleted=0 AND h.signed_date<'2026-01-01' AND NOT EXISTS (SELECT 1 FROM polaris_contract.contract_payment_term t WHERE t.deleted=0 AND t.contract_no=h.no)
UNION ALL SELECT 'ITEM_NOT_SIGNED', COUNT(*) FROM polaris_contract.contract_item i JOIN polaris_contract.contract_header h ON h.no=i.contract_no AND h.deleted=0 WHERE i.deleted=0 AND h.signed_date<'2026-01-01' AND i.signed_qty<i.qty
UNION ALL SELECT 'ITEM_NOT_DELIVERED', COUNT(*) FROM polaris_contract.contract_item i JOIN polaris_contract.contract_header h ON h.no=i.contract_no AND h.deleted=0 WHERE i.deleted=0 AND h.signed_date<'2026-01-01' AND i.delivered_qty<i.qty
UNION ALL SELECT 'ITEM_NO_SIGN', COUNT(*) FROM polaris_contract.contract_item i JOIN polaris_contract.contract_header h ON h.no=i.contract_no AND h.deleted=0 WHERE i.deleted=0 AND h.signed_date<'2026-01-01' AND NOT EXISTS (SELECT 1 FROM polaris_contract.contract_sign s WHERE s.deleted=0 AND s.item_id=i.id)
UNION ALL SELECT 'ITEM_NO_ACCEPT', COUNT(*) FROM polaris_contract.contract_item i JOIN polaris_contract.contract_header h ON h.no=i.contract_no AND h.deleted=0 WHERE i.deleted=0 AND h.signed_date<'2026-01-01' AND NOT EXISTS (SELECT 1 FROM polaris_contract.contract_acceptance a WHERE a.deleted=0 AND a.contract_no=h.no AND a.material_code=i.material_code AND a.qty=i.qty)
UNION ALL SELECT 'PAYPLAN_NOT_PAID', COUNT(*) FROM polaris_contract.contract_payment_plan pp JOIN polaris_contract.contract_header h ON h.no=pp.contract_no AND h.deleted=0 WHERE pp.deleted=0 AND h.signed_date<'2026-01-01' AND pp.status<>'PAID'
UNION ALL SELECT 'PAYPLAN_NO_ARAP', COUNT(*) FROM polaris_contract.contract_payment_plan pp JOIN polaris_contract.contract_header h ON h.no=pp.contract_no AND h.deleted=0 WHERE pp.deleted=0 AND h.signed_date<'2026-01-01' AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_ar_ap a WHERE a.deleted=0 AND a.payment_plan_no=pp.no)
UNION ALL SELECT 'PAYPLAN_NO_VOUCHER', COUNT(*) FROM polaris_contract.contract_payment_plan pp WHERE pp.deleted=0 AND pp.due_date<'2026-01-01' AND (pp.voucher_no IS NULL OR pp.voucher_no='')
UNION ALL SELECT 'PAYPLAN_NO_PAYMENT', COUNT(*) FROM polaris_contract.contract_payment_plan pp WHERE pp.deleted=0 AND pp.due_date<'2026-01-01' AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_payment f WHERE f.deleted=0 AND f.source_doc_no=pp.no)
UNION ALL SELECT 'ARAP_NOT_PAID', COUNT(*) FROM polaris_finance.fin_ar_ap WHERE deleted=0 AND date<'2026-01-01' AND status<>'PAID'
UNION ALL SELECT 'ARAP_NO_VOUCHER', COUNT(*) FROM polaris_finance.fin_ar_ap a WHERE a.deleted=0 AND a.date<'2026-01-01' AND NOT EXISTS (SELECT 1 FROM polaris_finance.fin_voucher v WHERE v.deleted=0 AND v.no=a.voucher_no)
UNION ALL SELECT 'VOUCHER_NOT_POSTED', COUNT(*) FROM polaris_finance.fin_voucher WHERE deleted=0 AND date<'2026-01-01' AND status<>'POSTED'
UNION ALL SELECT 'PAYMENT_NOT_PAID', COUNT(*) FROM polaris_finance.fin_payment WHERE deleted=0 AND date<'2026-01-01' AND status<>'PAID'
UNION ALL SELECT 'APPROVAL_RUNNING', COUNT(*) FROM settings.appr_instance WHERE deleted=0 AND created_at<'2026-01-01' AND status=0;
