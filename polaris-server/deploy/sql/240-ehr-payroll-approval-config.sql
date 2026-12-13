-- 240 HR-财务发薪审批配置（2026-12-13）
-- 场景 biz_type = ehr.payroll.approve，两级审批：人力资源中心负责人 → 财务中心负责人。
-- 审批人用 ORG_LEADER_BY_NAME 按中心名解析（李明=人力资源中心负责人，曾洋伟=财务中心负责人），
--   比硬编码账号稳健：负责人换人无需改配置。
-- 幂等：全部 INSERT IGNORE + 固定 ID，可重复执行；执行库 settings。
-- 配套：239 建表；后端 EhrPayrollApprovalSupport 发起、InternalApprovalCallbackController 回调。

USE settings;

-- 1) 业务场景：主表 ehr_payroll（BIZ_ROW，fk 无；按 bizId=单据ID 关联）
INSERT IGNORE INTO `cfg_biz_scene`
  (`id`, `app_code`, `biz_type`, `biz_name`, `form_schema`, `field_schema`, `table_bindings`,
   `perm_hint`, `source`, `sort`, `deleted`, `created_at`, `updated_at`, `subject_field`, `biz_id_kind`)
VALUES
  (9333, 'ehr', 'ehr.payroll.approve', '薪资核算审批',
   '[{"code":"payrollId","name":"薪资单ID","dataType":"STRING"},{"code":"no","name":"薪资单号","dataType":"STRING"},{"code":"period","name":"核算月份","dataType":"STRING"},{"code":"dept","name":"制单部门","dataType":"STRING"},{"code":"headCount","name":"人数","dataType":"NUMBER"},{"code":"totalGross","name":"应发合计","dataType":"NUMBER"},{"code":"totalDeduct","name":"扣款合计","dataType":"NUMBER"},{"code":"totalNet","name":"实发合计","dataType":"NUMBER"}]',
   '[{"code":"no","name":"薪资单号","source":"FORM","format":"text"},{"code":"period","name":"核算月份","source":"FORM","format":"text"},{"code":"dept","name":"制单部门","source":"FORM","format":"text"},{"code":"headCount","name":"人数","source":"FORM","format":"text"},{"code":"totalGross","name":"应发合计","source":"FORM","format":"money"},{"code":"totalDeduct","name":"扣款合计","source":"FORM","format":"money"},{"code":"totalNet","name":"实发合计","source":"FORM","format":"money"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]',
   '{"appCode":"ehr","subjectKey":"payrollId","tables":[{"table":"ehr_payroll","label":"薪资核算单","main":true,"mode":"BIZ_ROW"}]}',
   '薪资核算', 'REGISTER', 31, 0, NOW(), NOW(), 'payrollId', 'DOC');

-- 2) 审批模板：两级（人力资源中心负责人 → 财务中心负责人）
INSERT IGNORE INTO `cfg_approval_template`
  (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2129130000000000001, 'ehr_payroll_default', '薪资核算审批流程（HR负责人→财务负责人）', 'ehr', 'ehr.payroll.approve', '薪资核算', 1, 1,
   '人力资源中心负责人 → 财务中心负责人；通过后推财务应付+付款+工资费用/社保费用凭证', 0, NOW(), NOW());

-- 3) 审批步骤
INSERT IGNORE INTO `cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`,
   `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
VALUES
  (2129130000000000011, 2129130000000000001, 1, '人力资源中心审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24),
  (2129130000000000012, 2129130000000000001, 2, '财务中心审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24);

-- 4) 审批节点
INSERT IGNORE INTO `cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`,
   `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`,
   `created_at`, `updated_at`, `is_fallback`, `child_chain`)
VALUES
  (2129130000000000021, 2129130000000000001, 2129130000000000011, 1, '人力资源中心负责人', '', '',
   '[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0),
  (2129130000000000022, 2129130000000000001, 2129130000000000012, 2, '财务中心负责人', '', '',
   '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0);

-- 5) 审批页面配置
INSERT IGNORE INTO `cfg_approval_page`
  (`id`, `template_id`, `view`, `render_mode`, `config`, `route_path`, `version`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2129130000000000031, 2129130000000000001, 'APPROVAL', 'SECTIONS',
   '{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {applicantName}","tipExpr":"","sections":[{"key":"payroll","title":"薪资核算信息","columns":2,"emphasis":true,"fields":[{"key":"no","label":"薪资单号","source":"FORM","format":"text"},{"key":"period","label":"核算月份","source":"FORM","format":"text"},{"key":"dept","label":"制单部门","source":"FORM","format":"text"},{"key":"headCount","label":"人数","source":"FORM","format":"text"},{"key":"totalGross","label":"应发合计","source":"FORM","format":"money"},{"key":"totalDeduct","label":"扣款合计","source":"FORM","format":"money"},{"key":"totalNet","label":"实发合计","source":"FORM","format":"money"},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text"}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}',
   '', 1, 0, NOW(), NOW());

-- 校验
SELECT 'biz_scene' label, COUNT(*) cnt FROM cfg_biz_scene WHERE biz_type = 'ehr.payroll.approve' AND deleted = 0
UNION ALL SELECT 'template', COUNT(*) FROM cfg_approval_template WHERE code = 'ehr_payroll_default' AND deleted = 0
UNION ALL SELECT 'step', COUNT(*) FROM cfg_approval_step WHERE template_id = 2129130000000000001 AND deleted = 0
UNION ALL SELECT 'node', COUNT(*) FROM cfg_approval_node WHERE template_id = 2129130000000000001 AND deleted = 0
UNION ALL SELECT 'page', COUNT(*) FROM cfg_approval_page WHERE template_id = 2129130000000000001 AND deleted = 0;
