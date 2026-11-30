-- ============================================================
-- 108-expand-expense-dataset.sql
-- 报销数据扩容：2022-2025 每年补到 100 条，2026 年（1-11 月）补到 100 条，
-- 按现有 15/17/20/20/24 条补差额 85/83/80/80/76，共新增 404 条；
-- 同步补齐审批单、审批任务、会计凭证、附件元数据，保持全链路闭环。
--
-- 口径：
--   1. 单号沿用 BX-YYYYMMDD-NNNNNN，按年续号：2022 从 16、2023 从 18、
--      2024/2025 从 21、2026 从 97 开始，不与现有 96 条冲突。
--   2. 2022-2025 历史单据统一 PAID；2026 按 PAID/POSTED/APPROVED/
--      DRAFT/REJECTED 分布，状态与审批单、凭证、任务状态一致；历史业务日期
--      不生成 PENDING 在途单，避免审批运营页出现几万小时的假积压。
--   3. 已过账/已付款（PAID/POSTED）必须有 POSTED 凭证并回写 voucher_no；
--      DRAFT 不生成审批单，其余单据均有 2 步审批任务。
--   4. 每张报销单、每张凭证创建独立 file_object 元数据（复用 104 的 PDF 模板）。
--   5. 固定 ID 段 + INSERT IGNORE，可重复执行；执行前自动备份相关表。
--
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本（106 上执行）
-- ============================================================
SET NAMES utf8mb4;

-- ============ 0. 备份 ============
DROP TABLE IF EXISTS polaris_finance.bak_108_fin_expense;
CREATE TABLE polaris_finance.bak_108_fin_expense AS SELECT * FROM polaris_finance.fin_expense;
DROP TABLE IF EXISTS polaris_finance.bak_108_fin_voucher;
CREATE TABLE polaris_finance.bak_108_fin_voucher AS SELECT * FROM polaris_finance.fin_voucher;
DROP TABLE IF EXISTS settings.bak_108_appr_instance;
CREATE TABLE settings.bak_108_appr_instance AS SELECT * FROM settings.appr_instance;
DROP TABLE IF EXISTS settings.bak_108_appr_task;
CREATE TABLE settings.bak_108_appr_task AS SELECT * FROM settings.appr_task;
DROP TABLE IF EXISTS polaris_file.bak_108_file_object;
CREATE TABLE polaris_file.bak_108_file_object AS SELECT * FROM polaris_file.file_object;

-- ============ 1. 辅助表 ============
DROP TABLE IF EXISTS settings.seed_108_nums;
CREATE TABLE settings.seed_108_nums (n INT NOT NULL PRIMARY KEY) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO settings.seed_108_nums (n)
SELECT d1.d * 100 + d2.d * 10 + d3.d + 1 AS n
FROM (SELECT 0 d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
      UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d1
CROSS JOIN (SELECT 0 d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
      UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d2
CROSS JOIN (SELECT 0 d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
      UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d3
WHERE d1.d * 100 + d2.d * 10 + d3.d + 1 <= 404;

DROP TABLE IF EXISTS settings.seed_108_people;
CREATE TABLE settings.seed_108_people (
  rn INT NOT NULL PRIMARY KEY,
  applicant VARCHAR(64) NOT NULL,
  dept VARCHAR(64) NOT NULL,
  org_code VARCHAR(64) NOT NULL,
  account_id BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @rn := 0;
INSERT INTO settings.seed_108_people (rn, applicant, dept, org_code, account_id)
SELECT @rn := @rn + 1, x.applicant, x.dept, x.org_code, a.id
FROM (SELECT DISTINCT applicant, dept, org_code FROM polaris_finance.fin_expense WHERE deleted = 0) x
JOIN sso_ms.sso_account a ON a.deleted = 0 AND a.nickname = x.applicant
CROSS JOIN (SELECT @rn := 0) init;
SET @pcnt := (SELECT COUNT(*) FROM settings.seed_108_people);

DROP TABLE IF EXISTS settings.seed_108_expense_map;
CREATE TABLE settings.seed_108_expense_map (
  n INT NOT NULL PRIMARY KEY,
  yr INT NOT NULL,
  seq_y INT NOT NULL,
  seq_no INT NOT NULL,
  mon INT NOT NULL,
  biz_date DATE NOT NULL,
  no VARCHAR(40) NOT NULL,
  applicant VARCHAR(64) NOT NULL,
  dept VARCHAR(64) NOT NULL,
  org_code VARCHAR(64) NOT NULL,
  account_id BIGINT NOT NULL,
  expense_type VARCHAR(64) NOT NULL,
  reason VARCHAR(512) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  subject VARCHAR(128) NOT NULL,
  subject_code VARCHAR(64) NOT NULL,
  expense_reason VARCHAR(64) NOT NULL,
  invoice_type VARCHAR(64) NOT NULL,
  tax_rate DECIMAL(8,4) NOT NULL,
  tax_amount DECIMAL(18,2) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at DATETIME NOT NULL,
  expense_file_id BIGINT NOT NULL,
  voucher_id BIGINT NOT NULL,
  voucher_no VARCHAR(40) NOT NULL,
  voucher_file_id BIGINT NOT NULL,
  appr_id BIGINT NOT NULL,
  appr_no VARCHAR(64) NOT NULL,
  appr_status TINYINT NULL,
  callback_status TINYINT NULL,
  UNIQUE KEY uk_seed_108_no (no),
  UNIQUE KEY uk_seed_108_appr_no (appr_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO settings.seed_108_expense_map (
  n, yr, seq_y, seq_no, mon, biz_date, no, applicant, dept, org_code, account_id,
  expense_type, reason, amount, subject, subject_code, expense_reason,
  invoice_type, tax_rate, tax_amount, status, created_at,
  expense_file_id, voucher_id, voucher_no, voucher_file_id,
  appr_id, appr_no, appr_status, callback_status
)
SELECT c.n, c.yr, c.seq_y, c.seq_no, c.mon, c.biz_date,
       CONCAT('BX-', DATE_FORMAT(c.biz_date, '%Y%m%d'), '-', LPAD(c.seq_no, 6, '0')) AS no,
       c.applicant, c.dept, c.org_code, c.account_id,
       c.expense_type,
       CASE c.expense_type
         WHEN 'OFFICE' THEN CONCAT(c.yr, '年办公用品及耗材采购报销')
         WHEN 'TRAVEL' THEN CONCAT(c.yr, '年客户现场差旅费报销')
         WHEN 'ENTERTAIN' THEN CONCAT(c.yr, '年客户接待业务招待费报销')
         WHEN 'TRAIN' THEN CONCAT(c.yr, '年专业技能培训费报销')
         ELSE CONCAT(c.yr, '年日常其他费用报销')
       END AS reason,
       c.amount,
       CASE c.expense_type WHEN 'OFFICE' THEN '办公费' WHEN 'TRAVEL' THEN '差旅费'
            WHEN 'ENTERTAIN' THEN '业务招待费' WHEN 'TRAIN' THEN '培训费' ELSE '其他费用' END AS subject,
       CASE c.expense_type WHEN 'OFFICE' THEN '660202' WHEN 'TRAVEL' THEN '660102'
            WHEN 'ENTERTAIN' THEN '660103' WHEN 'TRAIN' THEN '660205' ELSE '660206' END AS subject_code,
       c.expense_type AS expense_reason,
       c.invoice_type,
       c.tax_rate,
       ROUND(c.amount * c.tax_rate / 100, 2) AS tax_amount,
       c.status,
       c.created_at,
       4700000000000000000 + c.n AS expense_file_id,
       3100000000010000000 + c.n AS voucher_id,
       CONCAT('PZ-', DATE_FORMAT(c.biz_date, '%Y%m%d'), '-', LPAD(940000 + c.n, 6, '0')) AS voucher_no,
       4800000000000000000 + c.n AS voucher_file_id,
       3100000000000000000 + c.n AS appr_id,
       CONCAT('SP-', DATE_FORMAT(c.biz_date, '%Y%m%d'), '-', LPAD(c.seq_no, 6, '0')) AS appr_no,
       CASE WHEN c.status IN ('PAID','POSTED','APPROVED') THEN 1
            WHEN c.status = 'REJECTED' THEN 2 ELSE NULL END AS appr_status,
       CASE WHEN c.status IN ('PAID','POSTED','APPROVED') THEN 2
            WHEN c.status = 'REJECTED' THEN 3 ELSE NULL END AS callback_status
FROM (
  SELECT b.*,
         CASE MOD(b.n, 5)
           WHEN 0 THEN 'OTHER' WHEN 1 THEN 'OFFICE' WHEN 2 THEN 'TRAVEL'
           WHEN 3 THEN 'ENTERTAIN' ELSE 'TRAIN' END AS expense_type,
         ROUND(800 + MOD(b.n * 137, 14000) + MOD(b.n * 13, 100) / 100, 2) AS amount,
         CASE MOD(b.n, 4) WHEN 0 THEN 0 WHEN 1 THEN 6 WHEN 2 THEN 9 ELSE 13 END AS tax_rate,
         CASE MOD(b.n, 3) WHEN 0 THEN 'RECEIPT' WHEN 1 THEN 'VAT_SPECIAL' ELSE 'VAT_NORMAL' END AS invoice_type,
         CASE WHEN b.yr < 2026 THEN 'PAID'
              ELSE CASE MOD(b.n, 13)
                     WHEN 0 THEN 'PAID' WHEN 1 THEN 'PAID' WHEN 2 THEN 'PAID' WHEN 3 THEN 'PAID'
                     WHEN 4 THEN 'POSTED' WHEN 5 THEN 'POSTED'
                     WHEN 6 THEN 'APPROVED' WHEN 7 THEN 'APPROVED'
                     WHEN 8 THEN 'APPROVED' WHEN 9 THEN 'APPROVED'
                     WHEN 10 THEN 'DRAFT' WHEN 11 THEN 'DRAFT'
                     ELSE 'REJECTED' END END AS status
  FROM (
    SELECT a.*,
           CASE a.yr
             WHEN 2022 THEN IF(a.seq_y <= 8, 1, 2 + FLOOR((a.seq_y - 9) / 7))
             WHEN 2023 THEN IF(a.seq_y <= 6, 1, 2 + FLOOR((a.seq_y - 7) / 7))
             WHEN 2024 THEN IF(a.seq_y <= 56, CEIL(a.seq_y / 7), 9 + FLOOR((a.seq_y - 57) / 6))
             WHEN 2025 THEN IF(a.seq_y <= 56, CEIL(a.seq_y / 7), 9 + FLOOR((a.seq_y - 57) / 6))
             ELSE IF(a.seq_y <= 6, 1, 2 + FLOOR((a.seq_y - 7) / 7))
           END AS mon,
           CASE a.yr WHEN 2022 THEN 15 WHEN 2023 THEN 17 WHEN 2024 THEN 20
                     WHEN 2025 THEN 20 ELSE 96 END + a.seq_y AS seq_no,
           STR_TO_DATE(CONCAT(a.yr, '-',
                     LPAD(CASE a.yr
                            WHEN 2022 THEN IF(a.seq_y <= 8, 1, 2 + FLOOR((a.seq_y - 9) / 7))
                            WHEN 2023 THEN IF(a.seq_y <= 6, 1, 2 + FLOOR((a.seq_y - 7) / 7))
                            WHEN 2024 THEN IF(a.seq_y <= 56, CEIL(a.seq_y / 7), 9 + FLOOR((a.seq_y - 57) / 6))
                            WHEN 2025 THEN IF(a.seq_y <= 56, CEIL(a.seq_y / 7), 9 + FLOOR((a.seq_y - 57) / 6))
                            ELSE IF(a.seq_y <= 6, 1, 2 + FLOOR((a.seq_y - 7) / 7))
                          END, 2, '0'), '-',
                     LPAD(MOD(a.n * 7, 28) + 1, 2, '0')), '%Y-%m-%d') AS biz_date,
           CONCAT(a.yr, '-',
                  LPAD(CASE a.yr
                         WHEN 2022 THEN IF(a.seq_y <= 8, 1, 2 + FLOOR((a.seq_y - 9) / 7))
                         WHEN 2023 THEN IF(a.seq_y <= 6, 1, 2 + FLOOR((a.seq_y - 7) / 7))
                         WHEN 2024 THEN IF(a.seq_y <= 56, CEIL(a.seq_y / 7), 9 + FLOOR((a.seq_y - 57) / 6))
                         WHEN 2025 THEN IF(a.seq_y <= 56, CEIL(a.seq_y / 7), 9 + FLOOR((a.seq_y - 57) / 6))
                         ELSE IF(a.seq_y <= 6, 1, 2 + FLOOR((a.seq_y - 7) / 7))
                       END, 2, '0'), '-',
                  LPAD(MOD(a.n * 7, 28) + 1, 2, '0'), ' 10:00:00') AS created_at
    FROM (
      SELECT num.n,
             CASE WHEN num.n <= 85 THEN 2022 WHEN num.n <= 168 THEN 2023
                  WHEN num.n <= 248 THEN 2024 WHEN num.n <= 328 THEN 2025 ELSE 2026 END AS yr,
             CASE WHEN num.n <= 85 THEN num.n WHEN num.n <= 168 THEN num.n - 85
                  WHEN num.n <= 248 THEN num.n - 168 WHEN num.n <= 328 THEN num.n - 248
                  ELSE num.n - 328 END AS seq_y,
             p.applicant, p.dept, p.org_code, p.account_id
      FROM settings.seed_108_nums num
      JOIN settings.seed_108_people p ON p.rn = MOD(num.n - 1, @pcnt) + 1
    ) a
  ) b
) c;

DROP TABLE IF EXISTS settings.seed_108_task_template;
CREATE TABLE settings.seed_108_task_template AS
SELECT * FROM settings.appr_task WHERE instance_id = 2800000000000000540 AND deleted = 0;

SET @seed_snapshot := (SELECT snapshot FROM settings.appr_instance WHERE id = 2800000000000000540);

START TRANSACTION;

-- ============ 2. 报销单 ============
INSERT IGNORE INTO polaris_finance.fin_expense
 (`id`,`no`,`applicant`,`expense_type`,`reason`,`amount`,`dept`,`subject`,`subject_code`,
  `expense_reason`,`invoice_type`,`tax_rate`,`tax_amount`,`file_ids`,`status`,`voucher_no`,
  `date`,`org_code`,`created_at`,`updated_at`,`deleted`)
SELECT 2026113000001800000 + n, no, applicant, expense_type, reason, amount, dept, subject, subject_code,
       expense_reason, invoice_type, tax_rate, tax_amount, CAST(expense_file_id AS CHAR), status,
       CASE WHEN status IN ('PAID','POSTED') THEN voucher_no ELSE '' END,
       biz_date, org_code, created_at, created_at, 0
FROM settings.seed_108_expense_map;

-- ============ 3. 报销附件 ============
INSERT IGNORE INTO polaris_file.file_object
 (`id`,`biz_type`,`visibility`,`original_name`,`content_type`,`size`,`sha256`,`storage_path`,
  `owner_type`,`owner_id`,`uploader_id`,`status`,`created_at`)
SELECT expense_file_id, 'finance_expense_attachment', 'PRIVATE', CONCAT('报销单-', no, '.pdf'),
       'application/pdf', 799,
       '2771a9e48645efd0f61b81066c50a189cc4b80ea6a1c91184ec10861e4576c25',
       'seed-templates/finance_expense.pdf', 'FIN_EXPENSE',
       CAST(2026113000001800000 + n AS CHAR), 0, 'NORMAL', created_at
FROM settings.seed_108_expense_map;

-- ============ 4. 已过账/已付款凭证 + 凭证附件 ============
INSERT IGNORE INTO polaris_finance.fin_voucher
 (`id`,`no`,`voucher_type`,`source_type`,`source_no`,`summary`,`subject`,`amount`,`status`,`date`,
  `creator`,`reviewer`,`poster`,`dept`,`contract_no`,`file_ids`,`org_code`,
  `created_at`,`updated_at`,`deleted`)
SELECT voucher_id, voucher_no, 'BX', 'EXPENSE', no,
       CONCAT(applicant, '报销', reason), subject, amount, 'POSTED', biz_date,
       applicant, '曹颖', '崔雪梅', dept, '', CAST(voucher_file_id AS CHAR), org_code,
       created_at, created_at, 0
FROM settings.seed_108_expense_map
WHERE status IN ('PAID','POSTED');

INSERT IGNORE INTO polaris_file.file_object
 (`id`,`biz_type`,`visibility`,`original_name`,`content_type`,`size`,`sha256`,`storage_path`,
  `owner_type`,`owner_id`,`uploader_id`,`status`,`created_at`)
SELECT voucher_file_id, 'finance_expense_attachment', 'PRIVATE', CONCAT('会计凭证-', voucher_no, '.pdf'),
       'application/pdf', 804,
       '84823c7d6502f3aeadb0125971784af7a71bad3c81465c638e856b46ceaabaf6',
       'seed-templates/finance_voucher.pdf', 'FIN_VOUCHER', CAST(voucher_id AS CHAR),
       0, 'NORMAL', created_at
FROM settings.seed_108_expense_map
WHERE status IN ('PAID','POSTED');

-- ============ 5. 审批单（DRAFT 不提交审批） ============
INSERT IGNORE INTO settings.appr_instance
 (`id`,`template_id`,`template_code`,`template_version`,`biz_type`,`biz_name`,
  `biz_id`,`biz_no`,`appr_no`,`title`,`applicant_id`,`applicant_name`,`org_path`,
  `form_data`,`snapshot`,`table_bindings`,`page_version`,
  `status`,`current_step`,`total_step`,`callback_status`,
  `finished_at`,`deleted`,`created_at`,`updated_at`,`urge_count`,`last_urge_at`)
SELECT appr_id, 9018, 'finance_expense_default', 1, 'finance.expense', '费用报销',
       CAST(2026113000001800000 + n AS CHAR), no, appr_no,
       CONCAT('费用报销 ', no, ' ', CAST(amount AS CHAR), ' 元'),
       account_id, applicant, org_code,
       JSON_OBJECT(
         'no', no, 'dept', dept, 'bizNo', no, 'amount', amount, 'reason', reason,
         'source', '全量补数(108-fix)', 'status', status, 'bizType', 'finance.expense',
         'fileIds', CAST(expense_file_id AS CHAR), 'orgPath', org_code, 'subject', subject,
         'applicant', applicant, 'submitter', applicant, 'expenseType', expense_type,
         'fin_expense.date', DATE_FORMAT(biz_date, '%Y-%m-%d'),
         'fin_expense.tax_rate', tax_rate,
         'fin_expense.tax_amount', tax_amount,
         'fin_expense.invoice_type', invoice_type
       ),
       @seed_snapshot, NULL, NULL,
       appr_status, 2, 2, callback_status,
       CASE WHEN appr_status IN (1,2) THEN DATE_ADD(created_at, INTERVAL 1 DAY) ELSE NULL END,
       0, created_at, created_at, 0, NULL
FROM settings.seed_108_expense_map
WHERE status <> 'DRAFT';

-- ============ 6. 审批任务（两步：部门审批 + 财务中心审批） ============
INSERT IGNORE INTO settings.appr_task
 (`id`,`instance_id`,`step_seq`,`step_name`,`node_id`,`node_seq`,`node_name`,
  `approver_id`,`approver_name`,`approver_source`,`delegate_owner_id`,`delegate_owner_name`,
  `task_kind`,`status`,`approve_mode`,`seq_in_node`,`opinion`,`acted_at`,`due_at`,
  `deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`)
SELECT 3200000000000000000 + m.n * 10 + t.step_seq,
       m.appr_id, t.step_seq, t.step_name, t.node_id, t.node_seq, t.node_name,
       t.approver_id, t.approver_name, t.approver_source,
       t.delegate_owner_id, t.delegate_owner_name, t.task_kind,
       CASE WHEN m.appr_status = 1 THEN 1 WHEN m.appr_status = 2 THEN 2 ELSE 0 END,
       t.approve_mode, t.seq_in_node,
       CASE WHEN m.appr_status = 1 THEN '同意' WHEN m.appr_status = 2 THEN '驳回' ELSE '' END,
       CASE WHEN m.appr_status IN (1,2) THEN DATE_ADD(m.created_at, INTERVAL 1 DAY) ELSE NULL END,
       t.due_at, 0, m.created_at, m.created_at,
       t.parent_node_id, t.branch_path, t.depth
FROM settings.seed_108_expense_map m
JOIN settings.appr_instance ai ON ai.id = m.appr_id AND ai.deleted = 0
JOIN settings.seed_108_task_template t ON 1 = 1
WHERE m.status <> 'DRAFT';

-- ============ 7. 编号规则水位推进 ============
UPDATE settings.cfg_code_rule
SET last_no = GREATEST(last_no, 172)
WHERE id = 11401 AND deleted = 0;

COMMIT;

-- ============ 8. 复核（全部应为 0 或预期值） ============
SELECT 'EXPENSE_TOTAL' chk, COUNT(*) n FROM polaris_finance.fin_expense WHERE deleted = 0
UNION ALL SELECT 'EXPENSE_2022', COUNT(*) FROM polaris_finance.fin_expense WHERE deleted = 0 AND date BETWEEN '2022-01-01' AND '2022-12-31'
UNION ALL SELECT 'EXPENSE_2023', COUNT(*) FROM polaris_finance.fin_expense WHERE deleted = 0 AND date BETWEEN '2023-01-01' AND '2023-12-31'
UNION ALL SELECT 'EXPENSE_2024', COUNT(*) FROM polaris_finance.fin_expense WHERE deleted = 0 AND date BETWEEN '2024-01-01' AND '2024-12-31'
UNION ALL SELECT 'EXPENSE_2025', COUNT(*) FROM polaris_finance.fin_expense WHERE deleted = 0 AND date BETWEEN '2025-01-01' AND '2025-12-31'
UNION ALL SELECT 'EXPENSE_2026', COUNT(*) FROM polaris_finance.fin_expense WHERE deleted = 0 AND date BETWEEN '2026-01-01' AND '2026-12-31'
UNION ALL SELECT 'NEW_NO_FILE', COUNT(*) FROM settings.seed_108_expense_map m JOIN polaris_finance.fin_expense e ON e.id = 2026113000001800000 + m.n WHERE e.file_ids IS NULL OR e.file_ids = ''
UNION ALL SELECT 'NEW_PAID_NO_VOUCHER', COUNT(*) FROM settings.seed_108_expense_map m JOIN polaris_finance.fin_expense e ON e.id = 2026113000001800000 + m.n WHERE e.status IN ('PAID','POSTED') AND (e.voucher_no IS NULL OR e.voucher_no = '')
UNION ALL SELECT 'NEW_SUBMIT_NO_APPR', COUNT(*) FROM settings.seed_108_expense_map m JOIN polaris_finance.fin_expense e ON e.id = 2026113000001800000 + m.n WHERE e.status <> 'DRAFT' AND NOT EXISTS (SELECT 1 FROM settings.appr_instance a WHERE a.biz_id = CAST(e.id AS CHAR) AND a.biz_type = 'finance.expense' AND a.deleted = 0)
UNION ALL SELECT 'NEW_APPR_TASK_NOT_2', COUNT(*) FROM settings.seed_108_expense_map m JOIN settings.appr_instance a ON a.id = m.appr_id WHERE m.status <> 'DRAFT' AND (SELECT COUNT(*) FROM settings.appr_task t WHERE t.instance_id = a.id AND t.deleted = 0) <> 2;
