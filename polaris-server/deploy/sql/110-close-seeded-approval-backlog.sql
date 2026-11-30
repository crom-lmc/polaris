-- ============================================================
-- 110 清理造数历史单据造成的审批积压
-- 背景：造数脚本把业务单据日期写进 appr_instance/appr_task 的 created_at，
--       2022-2026 的历史单据以「在途」状态挂在当前节点，审批运营页显示等待几万小时。
-- 处理：把在途的历史造数单结清为已通过，任务全部置为已通过；
--       报销同步为 PAID 并补 POSTED 凭证，应收应付同步为 APPROVED，
--       加班单同步业务表；全部改动先备份，脚本幂等可重复执行。
-- 注意：只处理 status=0 且当前仍有待审批任务、且创建时间早于一天前的单据，
--       不碰用户当天真实提交的审批。
-- ============================================================

START TRANSACTION;

-- 1. 待结清单据快照（备份前先固化名单；已存在的清单/备份不被复跑覆盖）
DROP TABLE IF EXISTS settings.seed_110_backlog_new;
CREATE TABLE settings.seed_110_backlog_new AS
SELECT a.id                    AS instance_id,
       a.biz_type,
       a.biz_id,
       a.biz_no,
       a.appr_no,
       a.applicant_name,
       a.created_at            AS instance_created_at,
       a.current_step,
       a.total_step,
       e.id                    AS expense_id,
       e.no                    AS expense_no,
       e.status                AS expense_status,
       e.date                  AS expense_date,
       e.amount                AS expense_amount,
       e.subject               AS expense_subject,
       e.applicant             AS expense_applicant,
       e.dept                  AS expense_dept,
       e.org_code              AS expense_org_code,
       r.id                    AS arap_id,
       o.id                    AS overtime_id
FROM settings.appr_instance a
LEFT JOIN polaris_finance.fin_expense e
       ON a.biz_type = 'finance.expense'
      AND e.id = CAST(a.biz_id AS UNSIGNED)
      AND e.deleted = 0
LEFT JOIN polaris_finance.fin_ar_ap r
       ON a.biz_type = 'finance.ar_ap'
      AND r.id = CAST(a.biz_id AS UNSIGNED)
      AND r.deleted = 0
LEFT JOIN ehr.ehr_overtime o
       ON a.biz_type = 'ehr.overtime.hr'
      AND o.id = CAST(a.biz_id AS UNSIGNED)
WHERE a.deleted = 0
  AND a.status = 0
  AND a.biz_type IN ('finance.expense', 'finance.ar_ap', 'ehr.overtime.hr')
  AND a.created_at < DATE_SUB(NOW(), INTERVAL 1 DAY)
  AND EXISTS (SELECT 1 FROM settings.appr_task t
               WHERE t.instance_id = a.id AND t.deleted = 0 AND t.status = 0);

CREATE INDEX idx_110_instance ON settings.seed_110_backlog_new (instance_id);
CREATE TABLE IF NOT EXISTS settings.seed_110_backlog LIKE settings.seed_110_backlog_new;
INSERT IGNORE INTO settings.seed_110_backlog SELECT * FROM settings.seed_110_backlog_new;
DROP TABLE settings.seed_110_backlog_new;

-- 2. 备份将被改动的数据（CREATE IF NOT EXISTS + INSERT IGNORE，复跑不覆盖首次备份）
DROP TABLE IF EXISTS settings.bak_110_appr_instance_new;
CREATE TABLE settings.bak_110_appr_instance_new AS
SELECT a.* FROM settings.appr_instance a
JOIN settings.seed_110_backlog b ON b.instance_id = a.id;
CREATE TABLE IF NOT EXISTS settings.bak_110_appr_instance LIKE settings.bak_110_appr_instance_new;
INSERT IGNORE INTO settings.bak_110_appr_instance SELECT * FROM settings.bak_110_appr_instance_new;
DROP TABLE settings.bak_110_appr_instance_new;

DROP TABLE IF EXISTS settings.bak_110_appr_task_new;
CREATE TABLE settings.bak_110_appr_task_new AS
SELECT t.* FROM settings.appr_task t
JOIN settings.seed_110_backlog b ON b.instance_id = t.instance_id
WHERE t.deleted = 0 AND t.status = 0;
CREATE TABLE IF NOT EXISTS settings.bak_110_appr_task LIKE settings.bak_110_appr_task_new;
INSERT IGNORE INTO settings.bak_110_appr_task SELECT * FROM settings.bak_110_appr_task_new;
DROP TABLE settings.bak_110_appr_task_new;

DROP TABLE IF EXISTS polaris_finance.bak_110_fin_expense_new;
CREATE TABLE polaris_finance.bak_110_fin_expense_new AS
SELECT e.* FROM polaris_finance.fin_expense e
JOIN settings.seed_110_backlog b ON b.expense_id = e.id;
CREATE TABLE IF NOT EXISTS polaris_finance.bak_110_fin_expense LIKE polaris_finance.bak_110_fin_expense_new;
INSERT IGNORE INTO polaris_finance.bak_110_fin_expense SELECT * FROM polaris_finance.bak_110_fin_expense_new;
DROP TABLE polaris_finance.bak_110_fin_expense_new;

DROP TABLE IF EXISTS polaris_finance.bak_110_fin_ar_ap_new;
CREATE TABLE polaris_finance.bak_110_fin_ar_ap_new AS
SELECT r.* FROM polaris_finance.fin_ar_ap r
JOIN settings.seed_110_backlog b ON b.arap_id = r.id;
CREATE TABLE IF NOT EXISTS polaris_finance.bak_110_fin_ar_ap LIKE polaris_finance.bak_110_fin_ar_ap_new;
INSERT IGNORE INTO polaris_finance.bak_110_fin_ar_ap SELECT * FROM polaris_finance.bak_110_fin_ar_ap_new;
DROP TABLE polaris_finance.bak_110_fin_ar_ap_new;

DROP TABLE IF EXISTS ehr.bak_110_ehr_overtime_new;
CREATE TABLE ehr.bak_110_ehr_overtime_new AS
SELECT o.* FROM ehr.ehr_overtime o
JOIN settings.seed_110_backlog b ON b.overtime_id = o.id;
CREATE TABLE IF NOT EXISTS ehr.bak_110_ehr_overtime LIKE ehr.bak_110_ehr_overtime_new;
INSERT IGNORE INTO ehr.bak_110_ehr_overtime SELECT * FROM ehr.bak_110_ehr_overtime_new;
DROP TABLE ehr.bak_110_ehr_overtime_new;

-- 3. 审批任务：待审批 -> 已通过（按创建时间 +1 天补写处理时间，不晚于当前时间）
UPDATE settings.appr_task t
JOIN settings.seed_110_backlog b ON b.instance_id = t.instance_id
SET t.status = 1,
    t.opinion = '造数补审：历史单据已结清',
    t.acted_at = LEAST(DATE_ADD(t.created_at, INTERVAL 1 DAY), NOW()),
    t.updated_at = NOW()
WHERE t.deleted = 0
  AND t.status = 0;

-- 4. 审批实例：进行中 -> 已通过，回调标记成功
UPDATE settings.appr_instance a
JOIN settings.seed_110_backlog b ON b.instance_id = a.id
SET a.status = 1,
    a.current_step = a.total_step,
    a.callback_status = 2,
    a.finished_at = LEAST(DATE_ADD(a.created_at, INTERVAL 1 DAY), NOW()),
    a.updated_at = NOW()
WHERE a.deleted = 0
  AND a.status = 0;

-- 5. 报销：PAID + 凭证（凭证与凭证附件在下一步生成）
UPDATE polaris_finance.fin_expense e
JOIN settings.seed_110_backlog b ON b.expense_id = e.id
SET e.status = 'PAID',
    e.updated_at = NOW()
WHERE e.deleted = 0
  AND e.status = 'PENDING';

-- 6. 应收应付：审批通过待收付
UPDATE polaris_finance.fin_ar_ap r
JOIN settings.seed_110_backlog b ON b.arap_id = r.id
SET r.status = 'APPROVED'
WHERE r.deleted = 0
  AND r.status = 'PENDING';

-- 7. 加班单：同步业务表为已通过（若业务单不存在则只结清审批）
UPDATE ehr.ehr_overtime o
JOIN settings.seed_110_backlog b ON b.overtime_id = o.id
SET o.status = 1,
    o.effective_hours = o.hours,
    o.approve_note = '造数补审：历史单据已结清'
WHERE o.status = 0;

-- 8. 报销凭证映射（固定 ID 段 + 自增序号，避开 108 脚本的 3100000000010000000~404 与 4800000000000000000~404）
DROP TABLE IF EXISTS settings.seed_110_voucher_map;
CREATE TABLE settings.seed_110_voucher_map (
  instance_id BIGINT NOT NULL PRIMARY KEY,
  expense_id BIGINT NOT NULL,
  voucher_id BIGINT NOT NULL,
  voucher_no VARCHAR(40) NOT NULL,
  voucher_file_id BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @rn_110 = 0;
INSERT INTO settings.seed_110_voucher_map (instance_id, expense_id, voucher_id, voucher_no, voucher_file_id)
SELECT instance_id, expense_id,
       3100000000010005000 + (@rn_110 := @rn_110 + 1) AS voucher_id,
       CONCAT('PZ-', DATE_FORMAT(expense_date, '%Y%m%d'), '-', LPAD(950000 + @rn_110, 6, '0')) AS voucher_no,
       4800000000000005000 + @rn_110 AS voucher_file_id
FROM settings.seed_110_backlog
WHERE expense_id IS NOT NULL
ORDER BY instance_id;

-- 9. 补 POSTED 凭证（已存在的凭证不重复写入）
INSERT IGNORE INTO polaris_finance.fin_voucher
 (`id`,`no`,`voucher_type`,`source_type`,`source_no`,`summary`,`subject`,`amount`,`status`,`date`,
  `creator`,`reviewer`,`poster`,`dept`,`contract_no`,`file_ids`,`org_code`,
  `created_at`,`updated_at`,`deleted`)
SELECT m.voucher_id, m.voucher_no, 'BX', 'EXPENSE', b.expense_no,
       CONCAT(b.expense_applicant, '报销', b.expense_no), b.expense_subject, b.expense_amount,
       'POSTED', b.expense_date,
       b.expense_applicant, '曹颖', '崔雪梅', b.expense_dept, '', CAST(m.voucher_file_id AS CHAR),
       b.expense_org_code, NOW(), NOW(), 0
FROM settings.seed_110_voucher_map m
JOIN settings.seed_110_backlog b ON b.instance_id = m.instance_id
WHERE NOT EXISTS (SELECT 1 FROM polaris_finance.fin_voucher v WHERE v.no = m.voucher_no);

-- 10. 凭证附件
INSERT IGNORE INTO polaris_file.file_object
 (`id`,`biz_type`,`visibility`,`original_name`,`content_type`,`size`,`sha256`,`storage_path`,
  `owner_type`,`owner_id`,`uploader_id`,`status`,`created_at`)
SELECT m.voucher_file_id, 'finance_expense_attachment', 'PRIVATE', CONCAT('会计凭证-', m.voucher_no, '.pdf'),
       'application/pdf', 804,
       '84823c7d6502f3aeadb0125971784af7a71bad3c81465c638e856b46ceaabaf6',
       'seed-templates/finance_voucher.pdf', 'FIN_VOUCHER', CAST(m.voucher_id AS CHAR),
       0, 'NORMAL', NOW()
FROM settings.seed_110_voucher_map m
WHERE NOT EXISTS (SELECT 1 FROM polaris_file.file_object f WHERE f.id = m.voucher_file_id);

-- 11. 报销单回写凭证号
UPDATE polaris_finance.fin_expense e
JOIN settings.seed_110_voucher_map m ON m.expense_id = e.id
SET e.voucher_no = m.voucher_no,
    e.updated_at = NOW()
WHERE (e.voucher_no IS NULL OR e.voucher_no = '')
  AND EXISTS (SELECT 1 FROM polaris_finance.fin_voucher v WHERE v.no = m.voucher_no);

COMMIT;

-- ============ 复核 ============
SELECT 'CLOSED_INSTANCES' item, COUNT(*) n FROM settings.seed_110_backlog;
SELECT 'REMAINING_RUNNING' item, COUNT(*) n
FROM settings.appr_instance a
WHERE a.deleted = 0 AND a.status = 0
  AND EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.instance_id = a.id AND t.deleted = 0 AND t.status = 0);
SELECT 'REMAINING_PENDING_TASKS' item, COUNT(*) n
FROM settings.appr_task t
JOIN settings.seed_110_backlog b ON b.instance_id = t.instance_id
WHERE t.deleted = 0 AND t.status = 0;
SELECT 'EXPENSE_PAID_NO_VOUCHER' item, COUNT(*) n
FROM settings.seed_110_backlog b
JOIN polaris_finance.fin_expense e ON e.id = b.expense_id
WHERE e.status IN ('PAID','POSTED') AND (e.voucher_no IS NULL OR e.voucher_no = '');
SELECT 'ARAP_STILL_PENDING' item, COUNT(*) n
FROM settings.seed_110_backlog b
JOIN polaris_finance.fin_ar_ap r ON r.id = b.arap_id
WHERE r.status = 'PENDING';
