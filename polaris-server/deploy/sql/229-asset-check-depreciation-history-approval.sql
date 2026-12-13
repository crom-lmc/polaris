-- 229 盘点/折旧历史单据补审批单（2026-12-13）
-- 背景：226/228 已为 asset.check.approve / asset.depreciation.approve 建好审批模板、步骤、节点与 biz_scene；
--       227 已把历史单据标为终态 + HISTORICAL，但历史单据本身没有审批实例，审批中心「我发起的/已审批」查不到。
-- 口径：
--   1) 只补 finance_status=HISTORICAL 且 approval_instance_id 为空、且尚无对应审批实例的历史单据；
--   2) 审批单状态固定 status=1（已通过）、任务 status=1（已通过），不产生待我审批待办；
--   3) 申请人：盘点取 checker、折旧取卡片 custodian，按姓名匹配账号；历史数据只有姓名，重名时取最小账号 ID（稳定口径）；
--   4) 部门审批人：按业务 org_code 精确匹配 ehr_org_node.code 的 leader，再按姓名匹配账号；
--   5) 折旧第二节点财务中心负责人取 EHR「财务中心」负责人；当前生产为曾洋伟；
--   6) 审批单 ID 由业务 ID 偏移生成，落在 2128905910000000000~2128905910000039999 预留段，不依赖执行顺序，可重复执行。
-- 幂等：审批实例/任务/业务表回填均带 NOT EXISTS 或空值条件；页面配置按 template_id+view 判重。
-- 依赖：先执行 226/227/228。

-- ---------- 0. 备份 ----------
CREATE TABLE IF NOT EXISTS settings.bak_229_appr_instance AS SELECT * FROM settings.appr_instance WHERE 1 = 0;
INSERT INTO settings.bak_229_appr_instance
SELECT * FROM settings.appr_instance
WHERE deleted = 0 AND biz_type IN ('asset.check.approve', 'asset.depreciation.approve');

CREATE TABLE IF NOT EXISTS settings.bak_229_appr_task AS SELECT * FROM settings.appr_task WHERE 1 = 0;
INSERT INTO settings.bak_229_appr_task
SELECT t.* FROM settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id AND i.deleted = 0
WHERE t.deleted = 0 AND i.biz_type IN ('asset.check.approve', 'asset.depreciation.approve');

CREATE TABLE IF NOT EXISTS polaris_asset.bak_229_ast_check AS
SELECT * FROM polaris_asset.ast_check WHERE 1 = 0;
INSERT INTO polaris_asset.bak_229_ast_check
SELECT * FROM polaris_asset.ast_check
WHERE deleted = 0 AND finance_status = 'HISTORICAL' AND approval_instance_id IS NULL;

CREATE TABLE IF NOT EXISTS polaris_asset.bak_229_ast_depreciation AS
SELECT * FROM polaris_asset.ast_depreciation WHERE 1 = 0;
INSERT INTO polaris_asset.bak_229_ast_depreciation
SELECT * FROM polaris_asset.ast_depreciation
WHERE deleted = 0 AND finance_status = 'HISTORICAL' AND approval_instance_id IS NULL;

-- ---------- 1. 补录映射表 ----------
-- 保留映射表便于审计：biz_id 为业务单据 ID（字符串），instance_id 为补录审批实例 ID。
CREATE TABLE IF NOT EXISTS settings.bak_229_check_appr_map (
  biz_id VARCHAR(64) NOT NULL,
  instance_id BIGINT NOT NULL,
  applicant_id BIGINT NOT NULL,
  applicant_name VARCHAR(64) NOT NULL,
  approver_id BIGINT NOT NULL,
  approver_name VARCHAR(64) NOT NULL,
  org_id BIGINT DEFAULT NULL,
  org_name VARCHAR(128) NOT NULL,
  biz_no VARCHAR(64) NOT NULL,
  title VARCHAR(200) NOT NULL,
  form_data MEDIUMTEXT,
  created_at DATETIME NOT NULL,
  finished_at DATETIME NOT NULL,
  PRIMARY KEY (biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='229盘点历史审批补录映射';

INSERT INTO settings.bak_229_check_appr_map
  (biz_id, instance_id, applicant_id, applicant_name, approver_id, approver_name,
   org_id, org_name, biz_no, title, form_data, created_at, finished_at)
SELECT CAST(c.id AS CHAR),
       2128905910000000000 + (c.id - 7230000000000000),
       COALESCE((SELECT MIN(a.id) FROM sso_ms.sso_account a
                 WHERE a.deleted = 0 AND a.nickname = c.checker), 2500000000000000031),
       COALESCE(c.checker, ''),
       COALESCE((SELECT MIN(a.id) FROM ehr.ehr_org_node o
                 JOIN sso_ms.sso_account a ON a.nickname = o.leader AND a.deleted = 0
                 WHERE o.deleted = 0 AND o.code = c.org_code), 2119703016825098241),
       COALESCE((SELECT o.leader FROM ehr.ehr_org_node o
                 WHERE o.deleted = 0 AND o.code = c.org_code), '王浩然'),
       o.id,
       COALESCE(o.name, ''),
       c.no,
       CONCAT('资产盘点审批 · ', COALESCE(c.check_name, c.no)),
       JSON_OBJECT('checkId', CAST(c.id AS CHAR), 'no', c.no,
                   'checkName', COALESCE(c.check_name, ''), 'scope', COALESCE(c.scope, ''),
                   'checker', COALESCE(c.checker, ''), 'dept', COALESCE(o.name, ''),
                   'applicant', COALESCE(c.checker, '')),
       c.created_at,
       DATE_ADD(c.created_at, INTERVAL 2 HOUR)
FROM polaris_asset.ast_check c
LEFT JOIN ehr.ehr_org_node o ON o.code = c.org_code AND o.deleted = 0
WHERE c.deleted = 0
  AND c.finance_status = 'HISTORICAL'
  AND c.approval_instance_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance i
                  WHERE i.deleted = 0 AND i.biz_type = 'asset.check.approve'
                    AND i.biz_id = CAST(c.id AS CHAR))
  AND NOT EXISTS (SELECT 1 FROM settings.bak_229_check_appr_map m WHERE m.biz_id = CAST(c.id AS CHAR));

CREATE TABLE IF NOT EXISTS settings.bak_229_dep_appr_map (
  biz_id VARCHAR(64) NOT NULL,
  instance_id BIGINT NOT NULL,
  applicant_id BIGINT NOT NULL,
  applicant_name VARCHAR(64) NOT NULL,
  approver_id BIGINT NOT NULL,
  approver_name VARCHAR(64) NOT NULL,
  finance_approver_id BIGINT NOT NULL,
  finance_approver_name VARCHAR(64) NOT NULL,
  org_id BIGINT DEFAULT NULL,
  org_name VARCHAR(128) NOT NULL,
  biz_no VARCHAR(64) NOT NULL,
  title VARCHAR(200) NOT NULL,
  form_data MEDIUMTEXT,
  created_at DATETIME NOT NULL,
  finished_at DATETIME NOT NULL,
  PRIMARY KEY (biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='229折旧历史审批补录映射';

INSERT INTO settings.bak_229_dep_appr_map
  (biz_id, instance_id, applicant_id, applicant_name, approver_id, approver_name,
   finance_approver_id, finance_approver_name, org_id, org_name, biz_no, title,
   form_data, created_at, finished_at)
SELECT CAST(d.id AS CHAR),
       2128905910000010000 + (d.id - 7240000000000000),
       COALESCE((SELECT MIN(a.id) FROM polaris_asset.ast_asset_card cd
                 JOIN sso_ms.sso_account a ON a.nickname = cd.custodian AND a.deleted = 0
                 WHERE cd.deleted = 0 AND cd.asset_no = d.card_no), 2500000000000000031),
       COALESCE((SELECT cd.custodian FROM polaris_asset.ast_asset_card cd
                 WHERE cd.deleted = 0 AND cd.asset_no = d.card_no), '曾洋伟'),
       COALESCE((SELECT MIN(a.id) FROM ehr.ehr_org_node o
                 JOIN sso_ms.sso_account a ON a.nickname = o.leader AND a.deleted = 0
                 WHERE o.deleted = 0 AND o.code = d.org_code), 2119703016825098241),
       COALESCE((SELECT o.leader FROM ehr.ehr_org_node o
                 WHERE o.deleted = 0 AND o.code = d.org_code), '王浩然'),
       COALESCE((SELECT MIN(a.id) FROM ehr.ehr_org_node o
                 JOIN sso_ms.sso_account a ON a.nickname = o.leader AND a.deleted = 0
                 WHERE o.deleted = 0 AND o.name = '财务中心'), 2500000000000000031),
       COALESCE((SELECT o.leader FROM ehr.ehr_org_node o
                 WHERE o.deleted = 0 AND o.name = '财务中心'), '曾洋伟'),
       o.id,
       COALESCE(o.name, ''),
       CONCAT(d.card_no, '|', d.period),
       CONCAT('资产折旧审批 · ', COALESCE(d.asset_name, d.card_no)),
       JSON_OBJECT('depreciationId', CAST(d.id AS CHAR),
                   'no', CONCAT(d.card_no, '|', d.period),
                   'cardNo', d.card_no, 'assetName', COALESCE(d.asset_name, ''),
                   'period', d.period, 'amount', CAST(d.amount AS CHAR),
                   'subject', COALESCE(d.subject, ''), 'dept', COALESCE(o.name, d.cost_center, ''),
                   'costCenter', COALESCE(d.cost_center, ''),
                   'applicant', COALESCE((SELECT cd.custodian FROM polaris_asset.ast_asset_card cd
                                          WHERE cd.deleted = 0 AND cd.asset_no = d.card_no), '曾洋伟')),
       d.created_at,
       DATE_ADD(d.created_at, INTERVAL 2 HOUR)
FROM polaris_asset.ast_depreciation d
LEFT JOIN ehr.ehr_org_node o ON o.code = d.org_code AND o.deleted = 0
WHERE d.deleted = 0
  AND d.finance_status = 'HISTORICAL'
  AND d.approval_instance_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance i
                  WHERE i.deleted = 0 AND i.biz_type = 'asset.depreciation.approve'
                    AND i.biz_id = CAST(d.id AS CHAR))
  AND NOT EXISTS (SELECT 1 FROM settings.bak_229_dep_appr_map m WHERE m.biz_id = CAST(d.id AS CHAR));

-- ---------- 2. 补审批实例 ----------
SET @check_tpl = (SELECT id FROM settings.cfg_approval_template WHERE biz_type = 'asset.check.approve' AND deleted = 0);
SET @dep_tpl = (SELECT id FROM settings.cfg_approval_template WHERE biz_type = 'asset.depreciation.approve' AND deleted = 0);
SET @check_snapshot = '{"version":1,"steps":[{"seq":1,"name":"部门审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","slaHours":24,"nodes":[{"nodeId":2128905900000000201,"seq":1,"name":"部门负责人","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER","levelOffset":0,"source":"FIELD:dept:ORG","toRoot":false}]}]}]}';
SET @dep_snapshot = '{"version":1,"steps":[{"seq":1,"name":"部门审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","slaHours":24,"nodes":[{"nodeId":2128905900000000202,"seq":1,"name":"部门负责人","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER","levelOffset":0,"source":"FIELD:dept:ORG","toRoot":false}]}]},{"seq":2,"name":"财务中心审批","conditionExpr":"","rejectAction":"END","branchPath":"","depth":0,"uiKind":"APPROVER","slaHours":24,"nodes":[{"nodeId":2128905900000000203,"seq":2,"name":"财务中心负责人","conditionExpr":"","isFallback":false,"approveMode":"ANY","allowSelf":0,"skipSame":1,"onEmpty":"BLOCK","approvers":[{"type":"ORG_LEADER_BY_NAME","code":"财务中心","levelOffset":0,"toRoot":false}]}]}]}';
SET @check_bindings = '{"appCode":"asset","subjectKey":"checkId","tables":[{"table":"ast_check","label":"资产盘点单","main":true,"mode":"MAIN_ROW"}]}';
SET @dep_bindings = '{"appCode":"asset","subjectKey":"depreciationId","tables":[{"table":"ast_depreciation","label":"资产折旧明细","main":true,"mode":"MAIN_ROW"}]}';

INSERT INTO settings.appr_instance
  (id, template_id, template_code, template_version, biz_type, biz_name, biz_id,
   subject_id, biz_id_kind, biz_no, appr_no, title, applicant_id, applicant_name,
   applicant_org_id, org_path, form_data, snapshot, table_bindings, page_version,
   status, current_step, total_step, callback_status, callback_url, finished_at,
   deleted, created_at, updated_at, urge_count, last_urge_at)
SELECT m.instance_id, @check_tpl, 'asset_check_default', 1,
       'asset.check.approve', '资产盘点', m.biz_id, m.biz_id, 'DOC',
       m.biz_no, CONCAT('SP-HIS-', m.biz_no), m.title, m.applicant_id, m.applicant_name,
       m.org_id, NULL, m.form_data, @check_snapshot, @check_bindings, NULL,
       1, 1, 1, 0, '', m.finished_at,
       0, m.created_at, m.finished_at, 0, NULL
FROM settings.bak_229_check_appr_map m
WHERE @check_tpl IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance i WHERE i.id = m.instance_id)
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance i
                  WHERE i.deleted = 0 AND i.biz_type = 'asset.check.approve' AND i.biz_id = m.biz_id);

INSERT INTO settings.appr_instance
  (id, template_id, template_code, template_version, biz_type, biz_name, biz_id,
   subject_id, biz_id_kind, biz_no, appr_no, title, applicant_id, applicant_name,
   applicant_org_id, org_path, form_data, snapshot, table_bindings, page_version,
   status, current_step, total_step, callback_status, callback_url, finished_at,
   deleted, created_at, updated_at, urge_count, last_urge_at)
SELECT m.instance_id, @dep_tpl, 'asset_depreciation_default', 1,
       'asset.depreciation.approve', '资产折旧', m.biz_id, m.biz_id, 'DOC',
       m.biz_no, CONCAT('SP-HIS-', REPLACE(m.biz_no, '|', '-')), m.title,
       m.applicant_id, m.applicant_name, m.org_id, NULL,
       m.form_data, @dep_snapshot, @dep_bindings, NULL,
       1, 2, 2, 0, '', m.finished_at,
       0, m.created_at, m.finished_at, 0, NULL
FROM settings.bak_229_dep_appr_map m
WHERE @dep_tpl IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance i WHERE i.id = m.instance_id)
  AND NOT EXISTS (SELECT 1 FROM settings.appr_instance i
                  WHERE i.deleted = 0 AND i.biz_type = 'asset.depreciation.approve' AND i.biz_id = m.biz_id);

-- ---------- 3. 补审批任务（历史已通过） ----------
INSERT INTO settings.appr_task
  (id, instance_id, step_seq, step_name, node_id, node_seq, node_name,
   parent_node_id, branch_path, depth, approver_id, approver_name, approver_source,
   delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode,
   seq_in_node, opinion, acted_at, due_at, deleted, created_at, updated_at)
SELECT 2128905910000020000 + (m.instance_id - 2128905910000000000),
       m.instance_id, 1, '部门审批', 2128905900000000201, 1, '部门负责人',
       NULL, '', 0, m.approver_id, m.approver_name, 'USER',
       NULL, NULL, 'APPROVE', 1, 'ANY',
       1, '历史数据补录：已审批', m.finished_at, NULL,
       0, m.created_at, m.finished_at
FROM settings.bak_229_check_appr_map m
WHERE NOT EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.id = 2128905910000020000 + (m.instance_id - 2128905910000000000))
  AND NOT EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.instance_id = m.instance_id AND t.step_seq = 1 AND t.deleted = 0);

INSERT INTO settings.appr_task
  (id, instance_id, step_seq, step_name, node_id, node_seq, node_name,
   parent_node_id, branch_path, depth, approver_id, approver_name, approver_source,
   delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode,
   seq_in_node, opinion, acted_at, due_at, deleted, created_at, updated_at)
SELECT 2128905910000030000 + 2 * (m.instance_id - 2128905910000010000),
       m.instance_id, 1, '部门审批', 2128905900000000202, 1, '部门负责人',
       NULL, '', 0, m.approver_id, m.approver_name, 'USER',
       NULL, NULL, 'APPROVE', 1, 'ANY',
       1, '历史数据补录：已审批', m.finished_at, NULL,
       0, m.created_at, m.finished_at
FROM settings.bak_229_dep_appr_map m
WHERE EXISTS (SELECT 1 FROM settings.appr_instance i WHERE i.id = m.instance_id)
  AND NOT EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.id = 2128905910000030000 + 2 * (m.instance_id - 2128905910000010000))
  AND NOT EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.instance_id = m.instance_id AND t.step_seq = 1 AND t.deleted = 0);

INSERT INTO settings.appr_task
  (id, instance_id, step_seq, step_name, node_id, node_seq, node_name,
   parent_node_id, branch_path, depth, approver_id, approver_name, approver_source,
   delegate_owner_id, delegate_owner_name, task_kind, status, approve_mode,
   seq_in_node, opinion, acted_at, due_at, deleted, created_at, updated_at)
SELECT 2128905910000030001 + 2 * (m.instance_id - 2128905910000010000),
       m.instance_id, 2, '财务中心审批', 2128905900000000203, 2, '财务中心负责人',
       NULL, '', 0, m.finance_approver_id, m.finance_approver_name, 'USER',
       NULL, NULL, 'APPROVE', 1, 'ANY',
       1, '历史数据补录：已审批', m.finished_at, NULL,
       0, m.created_at, m.finished_at
FROM settings.bak_229_dep_appr_map m
WHERE EXISTS (SELECT 1 FROM settings.appr_instance i WHERE i.id = m.instance_id)
  AND NOT EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.id = 2128905910000030001 + 2 * (m.instance_id - 2128905910000010000))
  AND NOT EXISTS (SELECT 1 FROM settings.appr_task t WHERE t.instance_id = m.instance_id AND t.step_seq = 2 AND t.deleted = 0);

-- ---------- 4. 回填业务表 ----------
UPDATE polaris_asset.ast_check c
JOIN settings.bak_229_check_appr_map m ON m.biz_id = CAST(c.id AS CHAR)
JOIN settings.appr_instance i ON i.id = m.instance_id AND i.deleted = 0
SET c.applicant_id = m.applicant_id,
    c.dept = CASE WHEN c.dept IS NULL OR c.dept = '' THEN m.org_name ELSE c.dept END,
    c.approval_instance_id = m.instance_id,
    c.updated_at = NOW()
WHERE c.deleted = 0 AND c.approval_instance_id IS NULL;

UPDATE polaris_asset.ast_depreciation d
JOIN settings.bak_229_dep_appr_map m ON m.biz_id = CAST(d.id AS CHAR)
JOIN settings.appr_instance i ON i.id = m.instance_id AND i.deleted = 0
SET d.applicant_id = m.applicant_id,
    d.approval_instance_id = m.instance_id,
    d.updated_at = NOW()
WHERE d.deleted = 0 AND d.approval_instance_id IS NULL;

-- ---------- 5. 审批详情页面配置（228 只建了模板/步骤/节点/biz_scene，缺 page 配置） ----------
INSERT INTO settings.cfg_approval_page
  (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT 2127050000000000034, @check_tpl, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"check","title":"盘点单信息","columns":2,"emphasis":true,"fields":[{"key":"no","label":"盘点单号","source":"FORM","format":"text"},{"key":"checkName","label":"盘点名称","source":"FORM","format":"text"},{"key":"scope","label":"盘点范围","source":"FORM","format":"text"},{"key":"checker","label":"盘点人","source":"FORM","format":"text"},{"key":"dept","label":"归属部门","source":"FORM","format":"text"},{"key":"applicant","label":"申请人","source":"FORM","format":"text"},{"key":"bizNo","label":"业务单号","source":"SYSTEM","format":"text"}]}],"actions":[]}',
       '', 1, 0, NOW(), NOW()
WHERE @check_tpl IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_page p
                  WHERE p.template_id = @check_tpl AND p.view = 'APPROVAL' AND p.deleted = 0);

INSERT INTO settings.cfg_approval_page
  (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT 2127050000000000035, @dep_tpl, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"depreciation","title":"折旧明细信息","columns":2,"emphasis":true,"fields":[{"key":"no","label":"折旧单号","source":"FORM","format":"text"},{"key":"cardNo","label":"资产编号","source":"FORM","format":"text"},{"key":"assetName","label":"资产名称","source":"FORM","format":"text"},{"key":"period","label":"会计期间","source":"FORM","format":"text"},{"key":"amount","label":"本期折旧额","source":"FORM","format":"money"},{"key":"subject","label":"折旧科目","source":"FORM","format":"text"},{"key":"dept","label":"归属部门","source":"FORM","format":"text"},{"key":"costCenter","label":"成本中心","source":"FORM","format":"text"},{"key":"applicant","label":"申请人","source":"FORM","format":"text"},{"key":"bizNo","label":"业务单号","source":"SYSTEM","format":"text"}]}],"actions":[]}',
       '', 1, 0, NOW(), NOW()
WHERE @dep_tpl IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_page p
                  WHERE p.template_id = @dep_tpl AND p.view = 'APPROVAL' AND p.deleted = 0);

-- ---------- 6. 校验 ----------
SELECT i.biz_type, i.status, COUNT(*) cnt
FROM settings.appr_instance i
WHERE i.deleted = 0 AND i.biz_type IN ('asset.check.approve', 'asset.depreciation.approve')
GROUP BY i.biz_type, i.status;

SELECT i.biz_type, t.step_seq, t.status, COUNT(*) cnt
FROM settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id AND i.deleted = 0
WHERE t.deleted = 0 AND i.biz_type IN ('asset.check.approve', 'asset.depreciation.approve')
GROUP BY i.biz_type, t.step_seq, t.status;

SELECT 'check_missing_instance' AS check_name, COUNT(*) AS cnt
FROM polaris_asset.ast_check c
WHERE c.deleted = 0 AND c.finance_status = 'HISTORICAL'
  AND (c.approval_instance_id IS NULL OR NOT EXISTS (
    SELECT 1 FROM settings.appr_instance i
    WHERE i.deleted = 0 AND i.biz_type = 'asset.check.approve' AND i.biz_id = CAST(c.id AS CHAR)))
UNION ALL
SELECT 'dep_missing_instance', COUNT(*)
FROM polaris_asset.ast_depreciation d
WHERE d.deleted = 0 AND d.finance_status = 'HISTORICAL'
  AND (d.approval_instance_id IS NULL OR NOT EXISTS (
    SELECT 1 FROM settings.appr_instance i
    WHERE i.deleted = 0 AND i.biz_type = 'asset.depreciation.approve' AND i.biz_id = CAST(d.id AS CHAR)));

SELECT '229 asset check & depreciation history approval done' AS result;
