-- 248 薪资异动审批（2026-12-13）
-- 需求：薪资异动必须走审批，审批链 = 异动人主管 → 人力资源中心 → 财务中心。
--   ① 异动人主管：ORG_LEADER + FIELD:employeeId:USER，取异动员工所在部门的负责人；
--   ② 人力资源中心：ORG_LEADER_BY_NAME（李明），与发薪审批同口径；
--   ③ 财务中心：ORG_LEADER_BY_NAME（曾洋伟），与发薪审批同口径。
-- 审批通过后异动状态 ACTIVE，才可被薪资核算单带入；驳回/撤回 REJECTED 可修改重提。
-- 幂等：固定 ID + INSERT IGNORE；状态值为应用层字符串，无需改表结构。执行库 settings。

USE settings;

-- 1) 业务场景：主表 ehr_salary_change（BIZ_ROW，按 bizId=异动ID 关联）
INSERT IGNORE INTO `cfg_biz_scene`
  (`id`, `app_code`, `biz_type`, `biz_name`, `form_schema`, `field_schema`, `table_bindings`,
   `perm_hint`, `source`, `sort`, `deleted`, `created_at`, `updated_at`, `subject_field`, `biz_id_kind`)
VALUES
  (9334, 'ehr', 'ehr.salary.change.approve', '薪资异动审批',
   '[{"code":"changeId","name":"异动ID","dataType":"STRING"},{"code":"employeeId","name":"异动员工ID","dataType":"STRING"},{"code":"empNo","name":"工号","dataType":"STRING"},{"code":"name","name":"姓名","dataType":"STRING"},{"code":"dept","name":"所属部门","dataType":"STRING"},{"code":"period","name":"归属月份","dataType":"STRING"},{"code":"type","name":"异动类型","dataType":"STRING"},{"code":"typeName","name":"异动类型名称","dataType":"STRING"},{"code":"reason","name":"事由","dataType":"STRING"},{"code":"amount","name":"金额","dataType":"NUMBER"},{"code":"signedAmount","name":"核算符号金额","dataType":"NUMBER"}]',
   '[{"code":"empNo","name":"工号","source":"FORM","format":"text"},{"code":"name","name":"姓名","source":"FORM","format":"text"},{"code":"dept","name":"所属部门","source":"FORM","format":"text"},{"code":"period","name":"归属月份","source":"FORM","format":"text"},{"code":"typeName","name":"异动类型","source":"FORM","format":"text"},{"code":"reason","name":"事由","source":"FORM","format":"text"},{"code":"amount","name":"金额","source":"FORM","format":"money"},{"code":"applicantName","name":"申请人","source":"SYSTEM","format":"text"}]',
   '{"appCode":"ehr","subjectKey":"employeeId","tables":[{"table":"ehr_salary_change","label":"薪资异动","main":true,"mode":"BIZ_ROW"}]}',
   '薪资异动', 'REGISTER', 32, 0, NOW(), NOW(), 'employeeId', 'DOC');

-- 2) 审批模板：三级
INSERT IGNORE INTO `cfg_approval_template`
  (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2129150000000000001, 'ehr_salary_change_default', '薪资异动审批流程（主管→HR→财务）', 'ehr', 'ehr.salary.change.approve', '薪资异动', 1, 1,
   '异动人所在部门负责人 → 人力资源中心负责人 → 财务中心负责人；通过后异动生效，可并入薪资核算单', 0, NOW(), NOW());

-- 3) 审批步骤
INSERT IGNORE INTO `cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`,
   `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
VALUES
  (2129150000000000011, 2129150000000000001, 1, '异动人主管审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24),
  (2129150000000000012, 2129150000000000001, 2, '人力资源中心审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24),
  (2129150000000000013, 2129150000000000001, 3, '财务中心审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24);

-- 4) 审批节点
--    第 1 级用 FIELD:employeeId:USER 从表单快照取异动员工，再由 EHR 反查其部门负责人；
--    第 2/3 级按组织名解析负责人，人员变动无需改配置。
INSERT IGNORE INTO `cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`,
   `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`,
   `created_at`, `updated_at`, `is_fallback`, `child_chain`)
VALUES
  (2129150000000000021, 2129150000000000001, 2129150000000000011, 1, '异动人部门负责人', '', '',
   '[{"type":"ORG_LEADER","source":"FIELD:employeeId:USER","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0),
  (2129150000000000022, 2129150000000000001, 2129150000000000012, 2, '人力资源中心负责人', '', '',
   '[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0),
  (2129150000000000023, 2129150000000000001, 2129150000000000013, 3, '财务中心负责人', '', '',
   '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0);

-- 5) 审批页面配置
INSERT IGNORE INTO `cfg_approval_page`
  (`id`, `template_id`, `view`, `render_mode`, `config`, `route_path`, `version`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2129150000000000031, 2129150000000000001, 'APPROVAL', 'SECTIONS',
   '{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {applicantName}","tipExpr":"","sections":[{"key":"change","title":"薪资异动信息","columns":2,"emphasis":true,"fields":[{"key":"empNo","label":"工号","source":"FORM","format":"text"},{"key":"name","label":"姓名","source":"FORM","format":"text"},{"key":"dept","label":"所属部门","source":"FORM","format":"text"},{"key":"period","label":"归属月份","source":"FORM","format":"text"},{"key":"typeName","label":"异动类型","source":"FORM","format":"text"},{"key":"reason","label":"事由","source":"FORM","format":"text"},{"key":"amount","label":"金额","source":"FORM","format":"money"},{"key":"applicantName","label":"申请人","source":"SYSTEM","format":"text"}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}',
   '', 1, 0, NOW(), NOW());

-- 校验
SELECT 'biz_scene' label, COUNT(*) cnt FROM cfg_biz_scene WHERE biz_type = 'ehr.salary.change.approve' AND deleted = 0
UNION ALL SELECT 'template', COUNT(*) FROM cfg_approval_template WHERE code = 'ehr_salary_change_default' AND deleted = 0
UNION ALL SELECT 'step', COUNT(*) FROM cfg_approval_step WHERE template_id = 2129150000000000001 AND deleted = 0
UNION ALL SELECT 'node', COUNT(*) FROM cfg_approval_node WHERE template_id = 2129150000000000001 AND deleted = 0
UNION ALL SELECT 'page', COUNT(*) FROM cfg_approval_page WHERE template_id = 2129150000000000001 AND deleted = 0;
