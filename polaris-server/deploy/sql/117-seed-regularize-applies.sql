-- 117-seed-regularize-applies.sql
-- 为「已转正」员工补造转正申请 + 对应审批数据（实例/任务/流水），转正日期 = 入职日期 + 试用期月数。
-- 生成范围：正式在职 status=40 或曾转正的离职 status=60 且 regularize_status=3，且「入职+试用期」不晚于今天（按日期判定已转正，当前 210 人）。
-- 不生成：试用期 30、待入职 25、离职且未转正的员工，以及按日期尚未到转正日的员工（避免出现未来日期）。
-- 业务单：ehr_regularize_apply（status=1 已通过），审批单：appr_instance（status=1 已通过）+ 两条已通过任务 + 审批流水。
-- 幂等：按固定 ID 段先备份再清理重插；单号消耗 settings.cfg_code_rule（REG / SP），last_no 取本批实际最大序号，可重复执行。

SET NAMES utf8mb4;
USE ehr;

-- ---------------------------------------------------------------------------
-- 0. 备份受影响数据（只备份本次固定 ID 段）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ehr.bak_117_regularize_apply LIKE ehr.ehr_regularize_apply;
CREATE TABLE IF NOT EXISTS settings.bak_117_appr_instance LIKE settings.appr_instance;
CREATE TABLE IF NOT EXISTS settings.bak_117_appr_task LIKE settings.appr_task;
CREATE TABLE IF NOT EXISTS settings.bak_117_appr_action LIKE settings.appr_action;

INSERT IGNORE INTO ehr.bak_117_regularize_apply
SELECT * FROM ehr.ehr_regularize_apply
WHERE id BETWEEN 9100000000000000001 AND 9100000000000000240;
INSERT IGNORE INTO settings.bak_117_appr_instance
SELECT * FROM settings.appr_instance
WHERE id BETWEEN 9200000000000000001 AND 9200000000000000240;
INSERT IGNORE INTO settings.bak_117_appr_task
SELECT * FROM settings.appr_task
WHERE instance_id BETWEEN 9200000000000000001 AND 9200000000000000240;
INSERT IGNORE INTO settings.bak_117_appr_action
SELECT * FROM settings.appr_action
WHERE instance_id BETWEEN 9200000000000000001 AND 9200000000000000240;

-- ---------------------------------------------------------------------------
-- 1. 幂等清理（子表 → 父表 → 业务表）
-- ---------------------------------------------------------------------------
DELETE FROM settings.appr_action
WHERE instance_id BETWEEN 9200000000000000001 AND 9200000000000000240;
DELETE FROM settings.appr_task
WHERE instance_id BETWEEN 9200000000000000001 AND 9200000000000000240;
DELETE FROM settings.appr_instance
WHERE id BETWEEN 9200000000000000001 AND 9200000000000000240;
DELETE FROM ehr.ehr_regularize_apply
WHERE id BETWEEN 9100000000000000001 AND 9100000000000000240;

-- ---------------------------------------------------------------------------
-- 2. 辅助表：用 AUTO_INCREMENT 生成确定性序号，避免 MySQL 5.7 会话变量在跨表扫描时失效
-- ---------------------------------------------------------------------------
DROP TABLE IF EXISTS ehr.tmp_117_reg_seed;
CREATE TABLE ehr.tmp_117_reg_seed (
  seq INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  employee_id BIGINT NOT NULL,
  emp_no VARCHAR(32),
  employee_name VARCHAR(64),
  account_id BIGINT,
  org_id BIGINT,
  org_code VARCHAR(32),
  org_name VARCHAR(128),
  org_path VARCHAR(255),
  position VARCHAR(128),
  hire_date DATE,
  probation_months TINYINT,
  expected_date DATE,
  regularize_date DATE,
  submit_at DATETIME,
  finish_at DATETIME,
  leader_account_id BIGINT,
  leader_name VARCHAR(64),
  hr_account_id BIGINT,
  hr_name VARCHAR(64),
  apply_no VARCHAR(64),
  appr_no VARCHAR(64)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO ehr.tmp_117_reg_seed
  (employee_id, emp_no, employee_name, account_id, org_id, org_code, org_name, org_path,
   position, hire_date, probation_months, expected_date, regularize_date, submit_at, finish_at,
   leader_account_id, leader_name, hr_account_id, hr_name, apply_no, appr_no)
SELECT
  e.id,
  e.emp_no,
  e.name,
  e.account_id,
  e.org_id,
  e.org_code,
  COALESCE(o.name, ''),
  TRIM(BOTH ' / ' FROM CONCAT_WS(' / ',
      CASE WHEN g.id IS NULL OR g.id = o.id THEN NULL ELSE g.name END,
      CASE WHEN p.id IS NULL OR p.id = o.id THEN NULL ELSE p.name END,
      COALESCE(o.name, ''))),
  COALESCE(e.position, ''),
  e.hire_date,
  CASE WHEN e.exempt_probation = 1 THEN 0 ELSE COALESCE(e.probation_months, 0) END,
  e.expected_regularize_date,
  DATE_ADD(e.hire_date, INTERVAL CASE WHEN e.exempt_probation = 1 THEN 0 ELSE COALESCE(e.probation_months, 0) END MONTH),
  LEAST(DATE_SUB(DATE_ADD(e.hire_date, INTERVAL CASE WHEN e.exempt_probation = 1 THEN 0 ELSE COALESCE(e.probation_months, 0) END MONTH), INTERVAL 7 DAY), NOW()),
  LEAST(DATE_ADD(e.hire_date, INTERVAL CASE WHEN e.exempt_probation = 1 THEN 0 ELSE COALESCE(e.probation_months, 0) END MONTH), NOW()),
  CASE WHEN le.id IS NULL OR le.id = e.id OR le.account_id IS NULL THEN hr.account_id ELSE le.account_id END,
  CASE WHEN le.id IS NULL OR le.id = e.id OR le.account_id IS NULL THEN hr.name ELSE le.name END,
  hr.account_id,
  hr.name,
  CONCAT('REG-', DATE_FORMAT(DATE_ADD(e.hire_date, INTERVAL CASE WHEN e.exempt_probation = 1 THEN 0 ELSE COALESCE(e.probation_months, 0) END MONTH), '%Y%m%d'), '-', ''),
  CONCAT('SP-', DATE_FORMAT(DATE_ADD(e.hire_date, INTERVAL CASE WHEN e.exempt_probation = 1 THEN 0 ELSE COALESCE(e.probation_months, 0) END MONTH), '%Y%m%d'), '-', '')
FROM ehr.ehr_employee e
LEFT JOIN ehr.ehr_org_node o ON o.id = e.org_id AND o.deleted = 0
LEFT JOIN ehr.ehr_org_node p ON p.id = o.parent_id AND p.deleted = 0
LEFT JOIN ehr.ehr_org_node g ON g.id = p.parent_id AND g.deleted = 0
LEFT JOIN ehr.ehr_employee le ON le.id = o.leader_employee_id AND le.deleted = 0
LEFT JOIN ehr.ehr_employee hr ON hr.id = 2300000000000000198 AND hr.deleted = 0
WHERE e.deleted = 0
  AND (e.status = 40 OR (e.status = 60 AND e.regularize_status = 3))
  AND DATE_ADD(e.hire_date, INTERVAL CASE WHEN e.exempt_probation = 1 THEN 0 ELSE COALESCE(e.probation_months, 0) END MONTH) <= CURDATE()
ORDER BY e.id;

-- 单号补齐（AUTO_INCREMENT 序号在上一句已确定）
UPDATE ehr.tmp_117_reg_seed
SET apply_no = CONCAT('REG-', DATE_FORMAT(regularize_date, '%Y%m%d'), '-', LPAD(seq, 6, '0')),
    appr_no  = CONCAT('SP-', DATE_FORMAT(regularize_date, '%Y%m%d'), '-', LPAD(900000 + seq, 6, '0'));

-- ---------------------------------------------------------------------------
-- 3. 业务转正申请：状态 1 已通过，转正日期 = 入职 + 试用期
-- ---------------------------------------------------------------------------
INSERT INTO ehr.ehr_regularize_apply
  (id, employee_id, emp_no, apply_no, employee_name, org_id, org_code, org_name, org_path,
   position, hire_date, probation_months, expected_regularize_date, regularize_date,
   self_review, work_summary, reason, next_plan, status,
   applicant_account_id, applicant_name, approval_instance_id, deleted, created_at, updated_at)
SELECT
  9100000000000000000 + s.seq,
  s.employee_id, s.emp_no, s.apply_no, s.employee_name, s.org_id, s.org_code, s.org_name, s.org_path,
  s.position, s.hire_date, s.probation_months,
  COALESCE(s.expected_date, s.regularize_date), s.regularize_date,
  CONCAT('试用期内承担', s.position, '岗位工作，熟悉业务流程与团队协作规范，按期完成各项任务。'),
  CONCAT('完成岗位日常交付，参与部门重点项目，工作质量与效率达到转正要求。'),
  CONCAT('试用期已满 ', s.probation_months, ' 个月，申请按期转正。'),
  '转正后继续提升专业能力，配合部门目标完成后续工作。',
  1,
  s.account_id, s.employee_name, 9200000000000000000 + s.seq, 0,
  s.submit_at, s.finish_at
FROM ehr.tmp_117_reg_seed s;

-- ---------------------------------------------------------------------------
-- 4. 审批实例：ehr.regularize / 已通过 / 两步全通过 / 业务ID指向转正申请单（DOC）
-- ---------------------------------------------------------------------------
INSERT INTO settings.appr_instance
  (id, template_id, template_code, template_version, biz_type, biz_name, biz_id, subject_id,
   biz_id_kind, biz_no, appr_no, title, applicant_id, applicant_name, applicant_org_id, org_path,
   form_data, snapshot, table_bindings, page_version, status, current_step, total_step,
   callback_status, callback_url, finished_at, deleted, created_at, updated_at, urge_count)
SELECT
  9200000000000000000 + s.seq,
  9002, 'ehr_regularize_default', 2, 'ehr.regularize', '转正审批',
  CAST(9100000000000000000 + s.seq AS CHAR), CAST(s.employee_id AS CHAR), 'DOC',
  s.apply_no, s.appr_no, CONCAT('转正审批 · ', s.employee_name),
  s.account_id, s.employee_name, s.org_id, s.org_path,
  JSON_OBJECT(
      'employeeId', CAST(s.employee_id AS CHAR),
      'empNo', s.emp_no,
      'applyNo', s.apply_no,
      'name', s.employee_name,
      'orgPath', s.org_path,
      'position', s.position,
      'hireDate', DATE_FORMAT(s.hire_date, '%Y-%m-%d'),
      'probationMonths', s.probation_months,
      'expectedRegularizeDate', DATE_FORMAT(COALESCE(s.expected_date, s.regularize_date), '%Y-%m-%d'),
      'regularizeDate', DATE_FORMAT(s.regularize_date, '%Y-%m-%d'),
      'selfReview', CONCAT('试用期内承担', s.position, '岗位工作，熟悉业务流程与团队协作规范，按期完成各项任务。'),
      'workSummary', '完成岗位日常交付，参与部门重点项目，工作质量与效率达到转正要求。',
      'reason', CONCAT('试用期已满 ', s.probation_months, ' 个月，申请按期转正。'),
      'nextPlan', '转正后继续提升专业能力，配合部门目标完成后续工作。',
      'probationText', CONCAT('试用期 ', s.probation_months, ' 个月'),
      'submitter', s.employee_name),
  '{"version":2,"steps":[{"seq":1,"name":"用人部门审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":2118015340128403458,"seq":1,"name":"部门负责人","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER","levelOffset":0,"toRoot":false}]}]},{"seq":2,"name":"人事主管审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":2118015340128403460,"seq":1,"name":"人事主管","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]}]}]}',
  '{"appCode":"ehr","subjectKey":"employeeId","tables":[{"table":"ehr_employee","label":"员工档案","main":true,"oneToOne":false,"mode":"MAIN_ROW"},{"table":"ehr_regularize_apply","fk":"employee_id","label":"转正申请","main":false,"oneToOne":false,"mode":"BIZ_ROW"}]}',
  NULL, 1, 2, 2, 2,
  'http://127.0.0.1:9006/internal/ehr/approval-callback', s.finish_at, 0,
  s.submit_at, s.finish_at, 0
FROM ehr.tmp_117_reg_seed s;

-- ---------------------------------------------------------------------------
-- 5. 审批任务：部门负责人 + 人事主管，均 status=1 已通过
-- ---------------------------------------------------------------------------
INSERT INTO settings.appr_task
  (id, instance_id, step_seq, step_name, node_id, node_seq, node_name,
   approver_id, approver_name, approver_source, task_kind, status, approve_mode,
   seq_in_node, opinion, acted_at, deleted, created_at, updated_at, parent_node_id, branch_path, depth)
SELECT
  9300000000000000000 + s.seq * 2 - 1, 9200000000000000000 + s.seq,
  1, '用人部门审批', 2118015340128403458, 1, '部门负责人',
  s.leader_account_id, s.leader_name, 'USER', 'APPROVE', 1, 'ANY', 0,
  '同意转正', DATE_SUB(s.finish_at, INTERVAL 1 DAY), 0, s.submit_at, s.finish_at, NULL, '', 0
FROM ehr.tmp_117_reg_seed s
UNION ALL
SELECT
  9300000000000000000 + s.seq * 2, 9200000000000000000 + s.seq,
  2, '人事主管审批', 2118015340128403460, 1, '人事主管',
  s.hr_account_id, s.hr_name, 'USER', 'APPROVE', 1, 'ANY', 0,
  '同意转正', s.finish_at, 0, s.submit_at, s.finish_at, NULL, '', 0
FROM ehr.tmp_117_reg_seed s;

-- ---------------------------------------------------------------------------
-- 6. 审批流水：SUBMIT + 两条 APPROVE
-- ---------------------------------------------------------------------------
INSERT INTO settings.appr_action
  (id, instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name,
   action, target_id, target_name, opinion, deleted, created_at, updated_at)
SELECT
  9400000000000000000 + s.seq * 3 - 2, 9200000000000000000 + s.seq, NULL, 0, NULL, '',
  s.account_id, s.employee_name, 'SUBMIT', NULL, '', '提交转正审批', 0, s.submit_at, s.submit_at
FROM ehr.tmp_117_reg_seed s
UNION ALL
SELECT
  9400000000000000000 + s.seq * 3 - 1, 9200000000000000000 + s.seq,
  9300000000000000000 + s.seq * 2 - 1, 1, 2118015340128403458, '部门负责人',
  s.leader_account_id, s.leader_name, 'APPROVE', NULL, '', '同意转正', 0,
  DATE_SUB(s.finish_at, INTERVAL 1 DAY), DATE_SUB(s.finish_at, INTERVAL 1 DAY)
FROM ehr.tmp_117_reg_seed s
UNION ALL
SELECT
  9400000000000000000 + s.seq * 3, 9200000000000000000 + s.seq,
  9300000000000000000 + s.seq * 2, 2, 2118015340128403460, '人事主管',
  s.hr_account_id, s.hr_name, 'APPROVE', NULL, '', '同意转正', 0,
  s.finish_at, s.finish_at
FROM ehr.tmp_117_reg_seed s;

-- ---------------------------------------------------------------------------
-- 7. 推进单号规则（固定值保证幂等）
-- ---------------------------------------------------------------------------
UPDATE settings.cfg_code_rule
SET last_no = (SELECT MAX(seq) FROM ehr.tmp_117_reg_seed),
    last_period = DATE_FORMAT(CURDATE(), '%Y%m'), updated_at = NOW()
WHERE table_name = 'ehr_regularize_apply' AND deleted = 0;
UPDATE settings.cfg_code_rule
SET last_no = 900000 + (SELECT MAX(seq) FROM ehr.tmp_117_reg_seed),
    last_period = DATE_FORMAT(CURDATE(), '%Y%m'), updated_at = NOW()
WHERE table_name = 'appr_instance' AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 8. 校验
-- ---------------------------------------------------------------------------
SELECT 'apply_rows' AS item, COUNT(*) AS cnt FROM ehr.ehr_regularize_apply
WHERE id BETWEEN 9100000000000000001 AND 9100000000000000240
UNION ALL
SELECT 'instance_rows', COUNT(*) FROM settings.appr_instance
WHERE id BETWEEN 9200000000000000001 AND 9200000000000000240
UNION ALL
SELECT 'task_rows', COUNT(*) FROM settings.appr_task
WHERE instance_id BETWEEN 9200000000000000001 AND 9200000000000000240
UNION ALL
SELECT 'action_rows', COUNT(*) FROM settings.appr_action
WHERE instance_id BETWEEN 9200000000000000001 AND 9200000000000000240
UNION ALL
SELECT 'future_regularize_date', COUNT(*) FROM ehr.ehr_regularize_apply
WHERE id BETWEEN 9100000000000000001 AND 9100000000000000240 AND regularize_date > CURDATE();

SELECT a.employee_name, a.regularize_date, a.apply_no, i.appr_no, i.status appr_status,
       (SELECT COUNT(*) FROM settings.appr_task t WHERE t.instance_id = i.id AND t.status = 1) approved_tasks
FROM ehr.ehr_regularize_apply a
JOIN settings.appr_instance i ON i.biz_id = CAST(a.id AS CHAR) AND i.biz_type = 'ehr.regularize'
WHERE a.id BETWEEN 9100000000000000001 AND 9100000000000000240
ORDER BY a.regularize_date DESC LIMIT 5;

-- ---------------------------------------------------------------------------
-- 9. 清理辅助表（备份表保留供回滚核对）
-- ---------------------------------------------------------------------------
DROP TABLE ehr.tmp_117_reg_seed;
