-- 259 薪资档案审批配置（2026-12-13）
-- 需求：薪资档案不可删除；新建/变更须审批，审批链 = 档案人部门主管 → 人力资源中心负责人（两级，
--   区别于薪资异动的三级：无财务节点）。审批通过后档案 EFFECTIVE 锁定编辑；变更走同一流程，通过后覆盖正式列。
-- 审批详情字段与档案查看抽屉一致：工号/姓名/部门/基本/岗位/补贴/绩效/工龄/生效日期/工资卡/开户行/变更事由。
-- 另登记制单人侧业务待办 ehr.salary.archive.todo（channel=1），与薪资异动待办同范式。
-- 幂等：固定 ID + INSERT IGNORE；执行库 settings。

USE settings;

-- 1) 业务场景：主表 ehr_salary_archive（BIZ_ROW，按 bizId=档案ID 关联）
INSERT IGNORE INTO `cfg_biz_scene`
  (`id`, `app_code`, `biz_type`, `biz_name`, `form_schema`, `field_schema`, `table_bindings`,
   `perm_hint`, `source`, `sort`, `deleted`, `created_at`, `updated_at`, `subject_field`, `biz_id_kind`)
VALUES
  (9335, 'ehr', 'ehr.salary.archive.approve', '薪资档案审批',
   '[{"code":"archiveId","name":"档案ID","dataType":"STRING"},{"code":"employeeId","name":"员工ID","dataType":"STRING"},{"code":"empNo","name":"工号","dataType":"STRING"},{"code":"name","name":"姓名","dataType":"STRING"},{"code":"orgCode","name":"部门编码","dataType":"STRING"},{"code":"baseSalary","name":"基本工资","dataType":"NUMBER"},{"code":"positionSalary","name":"岗位工资","dataType":"NUMBER"},{"code":"allowance","name":"补贴","dataType":"NUMBER"},{"code":"performanceSalary","name":"绩效","dataType":"NUMBER"},{"code":"senioritySalary","name":"工龄","dataType":"NUMBER"},{"code":"effectiveFrom","name":"生效日期","dataType":"STRING"},{"code":"bankAccount","name":"工资卡号","dataType":"STRING"},{"code":"bankName","name":"开户行","dataType":"STRING"},{"code":"bankBranch","name":"支行","dataType":"STRING"},{"code":"changeType","name":"类型","dataType":"STRING"},{"code":"changeRemark","name":"变更事由","dataType":"STRING"}]',
   '[{"code":"empNo","name":"工号","source":"FORM","format":"text"},{"code":"name","name":"姓名","source":"FORM","format":"text"},{"code":"orgCode","name":"部门编码","source":"FORM","format":"text"},{"code":"baseSalary","name":"基本工资","source":"FORM","format":"money"},{"code":"positionSalary","name":"岗位工资","source":"FORM","format":"money"},{"code":"allowance","name":"补贴","source":"FORM","format":"money"},{"code":"performanceSalary","name":"绩效","source":"FORM","format":"money"},{"code":"senioritySalary","name":"工龄","source":"FORM","format":"money"},{"code":"effectiveFrom","name":"生效日期","source":"FORM","format":"text"},{"code":"bankAccount","name":"工资卡号","source":"FORM","format":"text"},{"code":"bankName","name":"开户行","source":"FORM","format":"text"},{"code":"changeType","name":"类型","source":"FORM","format":"text"},{"code":"changeRemark","name":"变更事由","source":"FORM","format":"text"},{"code":"applicantName","name":"申请人","source":"SYSTEM","format":"text"}]',
   '{"appCode":"ehr","subjectKey":"employeeId","tables":[{"table":"ehr_salary_archive","label":"薪资档案","main":true,"mode":"BIZ_ROW"}]}',
   '薪资档案', 'REGISTER', 33, 0, NOW(), NOW(), 'employeeId', 'DOC');

-- 2) 审批模板：两级（档案人部门主管 → 人力资源中心负责人）
INSERT IGNORE INTO `cfg_approval_template`
  (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2129170000000000001, 'ehr_salary_archive_default', '薪资档案审批流程（部门主管→HR负责人）', 'ehr',
   'ehr.salary.archive.approve', '薪资档案', 1, 1,
   '档案人所在部门负责人 → 人力资源中心负责人；通过后档案生效并锁定，后续调整走变更', 0, NOW(), NOW());

-- 3) 审批步骤
INSERT IGNORE INTO `cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`,
   `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
VALUES
  (2129170000000000011, 2129170000000000001, 1, '档案人部门主管审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24),
  (2129170000000000012, 2129170000000000001, 2, '人力资源中心审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24);

-- 4) 审批节点：第 1 级取档案所属员工的部门负责人；第 2 级按组织名解析 HR 负责人
INSERT IGNORE INTO `cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`,
   `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`,
   `created_at`, `updated_at`, `is_fallback`, `child_chain`)
VALUES
  (2129170000000000021, 2129170000000000001, 2129170000000000011, 1, '档案人部门负责人', '', '',
   '[{"type":"ORG_LEADER","source":"FIELD:employeeId:USER","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0),
  (2129170000000000022, 2129170000000000001, 2129170000000000012, 2, '人力资源中心负责人', '', '',
   '[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0);

-- 5) 审批页面配置：字段与档案查看抽屉一致；两列版式与抽屉一致
INSERT IGNORE INTO `cfg_approval_page`
  (`id`, `template_id`, `view`, `render_mode`, `config`, `route_path`, `version`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2129170000000000031, 2129170000000000001, 'APPROVAL', 'SECTIONS',
   '{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {name}","tipExpr":"","sections":[{"key":"archive","title":"薪资档案信息","columns":2,"emphasis":true,"fields":[{"key":"empNo","label":"工号","source":"FORM","format":"text"},{"key":"name","label":"姓名","source":"FORM","format":"text"},{"key":"orgCode","label":"部门编码","source":"FORM","format":"text"},{"key":"baseSalary","label":"基本工资","source":"FORM","format":"money"},{"key":"positionSalary","label":"岗位工资","source":"FORM","format":"money"},{"key":"allowance","label":"补贴","source":"FORM","format":"money"},{"key":"performanceSalary","label":"绩效","source":"FORM","format":"money"},{"key":"senioritySalary","label":"工龄","source":"FORM","format":"money"},{"key":"effectiveFrom","label":"生效日期","source":"FORM","format":"text"},{"key":"bankAccount","label":"工资卡号","source":"FORM","format":"text"},{"key":"bankName","label":"开户行","source":"FORM","format":"text"},{"key":"changeType","label":"类型","source":"FORM","format":"text"},{"key":"changeRemark","label":"变更事由","source":"FORM","format":"text"},{"key":"applicantName","label":"申请人","source":"SYSTEM","format":"text"}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}',
   '', 1, 0, NOW(), NOW());

-- 6) 制单人侧业务待办规则（channel=1 站内待办）
INSERT IGNORE INTO cfg_notice_rule
  (id, code, app_code, module, name, title_tpl, content_tpl, channel, email, enabled, built_in, sort,
   receiver_account_ids, receiver_org_ids, deleted, created_at, updated_at)
VALUES
 (2129141000000000006,'ehr.salary.archive.todo','ehr','薪资管理','薪资档案待办',
   '待办：薪资档案 {bizNo}',
   '薪资档案单据「{title}」（{bizNo}）已提交，申请人：{applicantName}。请跟踪审批进度。详情：{link}',
   1, 0, 1, 0, 34, '', '', 0, NOW(), NOW());

-- 7) 核对
SELECT id, biz_type, biz_name FROM cfg_biz_scene WHERE biz_type = 'ehr.salary.archive.approve';
SELECT code, name FROM cfg_notice_rule WHERE code = 'ehr.salary.archive.todo';
