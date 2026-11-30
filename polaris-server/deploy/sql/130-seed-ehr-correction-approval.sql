-- =============================================================================
-- 130 - 补卡审批造数：为 128 造的补卡单补齐 settings 审批中心实例/任务/流水
-- 范围：128 造的补卡（ID 4.400e18+ 段，work_date 2022-01-01~2026-10-31），共 1148 条。
-- 口径：全部已通过（status=1）；申请人=员工本人；审批任务审批人/委托人=wanghaoran，
--       保证演示账号在审批详情「我发起的/参与者校验」下可见；业务表 approval_instance_id 回填。
-- 幂等：固定 ID 段 + NOT EXISTS + 仅处理 approval_instance_id IS NULL 的补卡；备份表用 IF NOT EXISTS。
-- ID 段：instance 9003... / task 9004... / action 9005...（避开 128 的 9.210/9.215/9.220 段）。
-- 依赖：129 场景配置（biz_type=ehr.correction，模板 2127050000000000001）；128 补卡业务数据。
-- =============================================================================

USE settings;

-- 演示账号 wanghaoran
SELECT id INTO @hr_account_id FROM sso_ms.sso_account WHERE username = 'wanghaoran' AND deleted = 0 LIMIT 1;
SET @hr_account_id = IFNULL(@hr_account_id, 2119703016825098241);

-- 备份：仅结构 + 本次将处理的存量（重跑不覆盖首次备份）
CREATE TABLE IF NOT EXISTS settings.bak_130_appr_instance AS SELECT * FROM settings.appr_instance WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS settings.bak_130_appr_task AS SELECT * FROM settings.appr_task WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS settings.bak_130_appr_action AS SELECT * FROM settings.appr_action WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS ehr.bak_130_attendance_correction AS SELECT * FROM ehr.ehr_attendance_correction WHERE 1 = 0;

-- 临时表：待造补卡（128 段 + 无审批单）
DROP TEMPORARY TABLE IF EXISTS tmp130_corr;
CREATE TEMPORARY TABLE tmp130_corr (
  rn INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  id BIGINT NOT NULL,
  employee_id BIGINT NOT NULL,
  account_id BIGINT DEFAULT NULL,
  employee_name VARCHAR(64) NOT NULL,
  org_code VARCHAR(32) NOT NULL,
  work_date DATE NOT NULL,
  correction_no VARCHAR(32) NOT NULL,
  type VARCHAR(16) NOT NULL,
  punch_type VARCHAR(8) NOT NULL,
  punch_time DATETIME NOT NULL,
  reason VARCHAR(255) NOT NULL,
  approved_at DATETIME NOT NULL,
  KEY idx_corr_id (id)
) ENGINE=InnoDB;

INSERT INTO tmp130_corr
  (id, employee_id, account_id, employee_name, org_code, work_date, correction_no,
   type, punch_type, punch_time, reason, approved_at)
SELECT c.id, c.employee_id, c.applicant_account_id, IFNULL(c.applicant_name, e.name), IFNULL(e.org_code, ''),
       c.work_date, IFNULL(c.correction_no, CAST(c.id AS CHAR)),
       c.type, c.punch_type, c.punch_time, c.reason,
       IFNULL(c.approved_at, DATE_ADD(c.work_date, INTERVAL 2 DAY))
FROM ehr.ehr_attendance_correction c
LEFT JOIN ehr.ehr_employee e ON e.id = c.employee_id
WHERE c.id BETWEEN 4400000000000000001 AND 4400999999999999999
  AND c.work_date BETWEEN '2022-01-01' AND '2026-10-31'
  AND c.deleted = 0
  AND c.approval_instance_id IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM settings.appr_instance i
    WHERE i.biz_type = 'ehr.correction' AND i.biz_id = CAST(c.id AS CHAR)
  )
ORDER BY c.work_date, c.id;

-- 备份业务表存量
INSERT IGNORE INTO ehr.bak_130_attendance_correction
SELECT c.* FROM ehr.ehr_attendance_correction c JOIN tmp130_corr t ON t.id = c.id;

-- 审批实例快照（一级：人力资源中心负责人）
SET @snap_corr = '{"version":1,"steps":[{"seq":1,"name":"人力资源中心审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","nodes":[{"nodeId":2127050000000000021,"seq":1,"name":"人力资源中心负责人","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]}]}]}';
SET @bind_corr = '{"appCode":"ehr","subjectKey":"employeeId","tables":[{"table":"ehr_employee","label":"员工档案","main":true,"mode":"MAIN_ROW"},{"table":"ehr_attendance_correction","fk":"employee_id","label":"补卡申请","main":false,"mode":"BIZ_ROW"}]}';

-- 临时表：审批实例（显式固定段 ID，避开 MySQL5.7 临时表大 AUTO_INCREMENT 起始值失败）
DROP TEMPORARY TABLE IF EXISTS tmp130_inst;
CREATE TEMPORARY TABLE tmp130_inst (
  id BIGINT NOT NULL PRIMARY KEY,
  corr_id BIGINT NOT NULL,
  rn INT NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp130_inst (id, corr_id, rn)
SELECT 9003000000000000000 + rn, id, rn FROM tmp130_corr ORDER BY rn;

INSERT IGNORE INTO settings.appr_instance
  (id, template_id, template_code, template_version, biz_type, biz_name, biz_id, subject_id, biz_id_kind,
   biz_no, appr_no, title, applicant_id, applicant_name, applicant_org_id, org_path, form_data, snapshot,
   table_bindings, page_version, status, current_step, total_step, callback_status, callback_url,
   finished_at, deleted, created_at, updated_at, urge_count, last_urge_at)
SELECT i.id, 2127050000000000001, 'ehr_correction_default', 1, 'ehr.correction', '补卡',
       CAST(c.id AS CHAR), CAST(c.employee_id AS CHAR), 'DOC', c.correction_no,
       CONCAT('SP-', DATE_FORMAT(DATE_SUB(c.approved_at, INTERVAL 2 DAY), '%Y%m'), '-', LPAD(CAST(i.id AS CHAR), 19, '0')),
       CONCAT('补卡审批 · ', c.employee_name, ' · ', c.work_date),
       IFNULL(c.account_id, @hr_account_id), c.employee_name, NULL, c.org_code,
       JSON_OBJECT('employeeId', CAST(c.employee_id AS CHAR), 'empNo', '', 'name', c.employee_name,
                   'workDate', DATE_FORMAT(c.work_date, '%Y-%m-%d'), 'correctionNo', c.correction_no,
                   'type', c.type, 'typeName', IF(c.type = 'MISSING_PUNCH', '缺卡补卡', '加班补卡'),
                   'punchType', c.punch_type,
                   'punchTypeName', IF(c.punch_type = 'IN', '上班卡（IN）', '下班卡（OUT）'),
                   'punchTime', DATE_FORMAT(c.punch_time, '%Y-%m-%d %H:%i:%s'),
                   'reason', c.reason, 'submitter', c.employee_name),
       @snap_corr, @bind_corr, 1, 1, 1, 1, 2,
       'http://10.2.0.7:9080/internal/ehr/approval-callback',
       c.approved_at, 0, DATE_SUB(c.approved_at, INTERVAL 1 DAY), DATE_SUB(c.approved_at, INTERVAL 1 DAY), 0, NULL
FROM tmp130_corr c JOIN tmp130_inst i ON i.rn = c.rn
WHERE NOT EXISTS (SELECT 1 FROM settings.appr_instance x WHERE x.id = i.id);

INSERT IGNORE INTO settings.bak_130_appr_instance
SELECT i.* FROM settings.appr_instance i JOIN tmp130_inst t ON t.id = i.id;

-- 审批任务（审批人/委托人均为 wanghaoran，保证可见）
DROP TEMPORARY TABLE IF EXISTS tmp130_task;
CREATE TEMPORARY TABLE tmp130_task (
  id BIGINT NOT NULL PRIMARY KEY,
  instance_id BIGINT NOT NULL
) ENGINE=InnoDB;
INSERT INTO tmp130_task (id, instance_id)
SELECT 9004000000000000000 + rn, id FROM tmp130_inst ORDER BY rn;

INSERT IGNORE INTO settings.appr_task
  (id, instance_id, step_seq, step_name, node_id, node_seq, node_name, approver_id, approver_name,
   approver_source, delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode, seq_in_node,
   opinion, acted_at, due_at, deleted, created_at, updated_at, parent_node_id, branch_path, depth)
SELECT tk.id, tk.instance_id, 1, '人力资源中心审批', 2127050000000000021, 1, '人力资源中心负责人',
       @hr_account_id, '王浩然', 'USER', @hr_account_id, '王浩然', 'APPROVE', 1, 'ANY', 0,
       '审批通过', i.finished_at, NULL, 0, i.created_at, i.finished_at, NULL, '', 0
FROM tmp130_task tk JOIN settings.appr_instance i ON i.id = tk.instance_id
WHERE i.biz_type = 'ehr.correction'
  AND NOT EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.id = tk.id);

INSERT IGNORE INTO settings.bak_130_appr_task
SELECT t.* FROM settings.appr_task t JOIN tmp130_task k ON k.id = t.id;

-- 审批流水：SUBMIT + APPROVE（用会话变量 @rn 生成固定段 ID，避免 AUTO_INCREMENT 大值问题）
DROP TEMPORARY TABLE IF EXISTS tmp130_act;
CREATE TEMPORARY TABLE tmp130_act (
  id BIGINT NOT NULL PRIMARY KEY,
  instance_id BIGINT NOT NULL,
  task_id BIGINT NOT NULL,
  step_seq INT NOT NULL,
  node_id BIGINT NOT NULL,
  node_name VARCHAR(64) NOT NULL,
  actor_id BIGINT NOT NULL,
  actor_name VARCHAR(64) NOT NULL,
  action VARCHAR(16) NOT NULL,
  opinion VARCHAR(500) NOT NULL,
  created_at DATETIME NOT NULL
) ENGINE=InnoDB;
SET @rn = 0;
INSERT INTO tmp130_act
  (id, instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name, action, opinion, created_at)
SELECT 9005000000000000000 + (@rn := @rn + 1), i.id, 0, 0, 0, '', i.applicant_id, i.applicant_name, 'SUBMIT', '提交申请', i.created_at
FROM settings.appr_instance i JOIN tmp130_inst k ON k.id = i.id WHERE i.biz_type = 'ehr.correction' ORDER BY i.id;
SET @rn = (SELECT COUNT(*) FROM tmp130_act);
INSERT INTO tmp130_act
  (id, instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name, action, opinion, created_at)
SELECT 9005000000000000000 + (@rn := @rn + 1), i.id, t.id, 1, 2127050000000000021, '人力资源中心负责人', t.approver_id, t.approver_name, 'APPROVE', '审批通过', t.acted_at
FROM settings.appr_instance i
JOIN tmp130_inst k ON k.id = i.id
JOIN settings.appr_task t ON t.instance_id = i.id
WHERE i.biz_type = 'ehr.correction' AND t.step_seq = 1 ORDER BY i.id;

INSERT IGNORE INTO settings.appr_action
  (id, instance_id, task_id, step_seq, node_id, node_name, actor_id, actor_name, action, target_id,
   target_name, opinion, deleted, created_at, updated_at)
SELECT a.id, a.instance_id, a.task_id, a.step_seq, a.node_id, a.node_name, a.actor_id, a.actor_name,
       a.action, NULL, '', a.opinion, 0, a.created_at, a.created_at
FROM tmp130_act a
WHERE NOT EXISTS (SELECT 1 FROM settings.appr_action x WHERE x.id = a.id);

INSERT IGNORE INTO settings.bak_130_appr_action
SELECT a.* FROM settings.appr_action a JOIN tmp130_act k ON k.id = a.id;

-- 回填业务表 approval_instance_id（仅本次造的单）
UPDATE ehr.ehr_attendance_correction c
JOIN tmp130_inst i ON i.corr_id = c.id
JOIN settings.appr_instance a ON a.id = i.id
SET c.approval_instance_id = a.id
WHERE c.approval_instance_id IS NULL;

-- 校验输出
SELECT 'corr_target' label, COUNT(*) cnt FROM tmp130_corr
UNION ALL SELECT 'appr_instance', COUNT(*) FROM settings.appr_instance WHERE biz_type = 'ehr.correction'
UNION ALL SELECT 'appr_task', COUNT(*) FROM settings.appr_task t JOIN settings.appr_instance i ON i.id = t.instance_id WHERE i.biz_type = 'ehr.correction'
UNION ALL SELECT 'appr_action', COUNT(*) FROM settings.appr_action a JOIN settings.appr_instance i ON i.id = a.instance_id WHERE i.biz_type = 'ehr.correction'
UNION ALL SELECT 'corr_with_inst', COUNT(*) FROM ehr.ehr_attendance_correction WHERE id BETWEEN 4400000000000000001 AND 4400999999999999999 AND approval_instance_id IS NOT NULL
UNION ALL SELECT 'task_delegate_admin', COUNT(*) FROM settings.appr_task t JOIN settings.appr_instance i ON i.id = t.instance_id WHERE i.biz_type = 'ehr.correction' AND t.delegate_owner_id = @hr_account_id
UNION ALL SELECT 'result', 'PROD-OK';
