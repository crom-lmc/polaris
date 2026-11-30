-- =============================================================================
-- 129 - 补卡接入审批中心：新增 settings 审批场景 / 模板 / 页面配置
-- 场景 biz_type = ehr.correction，一级审批（人力资源中心负责人），审批页面 1 列。
-- 幂等：全部 INSERT IGNORE + 固定 ID；settings 库执行。
-- 配套：128 补卡业务数据；130 补卡审批实例造数；后端 AttendanceCorrectionServiceImpl 发起/回调。
-- 备份：cfg_* 均为配置表，INSERT IGNORE 不覆盖存量，无需备份；如需回滚按固定 ID DELETE。
-- =============================================================================

USE settings;

-- 1) 业务场景：表绑定 ehr_attendance_correction（BIZ_ROW，fk=employee_id）+ 员工档案（MAIN_ROW）
INSERT IGNORE INTO `cfg_biz_scene`
  (`id`, `app_code`, `biz_type`, `biz_name`, `form_schema`, `field_schema`, `table_bindings`,
   `perm_hint`, `source`, `sort`, `deleted`, `created_at`, `updated_at`, `subject_field`, `biz_id_kind`)
VALUES
  (9322, 'ehr', 'ehr.correction', '补卡审批',
   '[{"code":"employeeId","name":"员工","dataType":"USER"},{"code":"empNo","name":"工号","dataType":"STRING"},{"code":"name","name":"姓名","dataType":"STRING"},{"code":"workDate","name":"补卡日期","dataType":"DATE"},{"code":"correctionNo","name":"补卡单号","dataType":"STRING"},{"code":"typeName","name":"补卡类型","dataType":"STRING"},{"code":"punchTypeName","name":"打卡类型","dataType":"STRING"},{"code":"punchTime","name":"补卡时间","dataType":"STRING"},{"code":"reason","name":"补卡事由","dataType":"STRING"}]',
   '[{"code":"name","name":"姓名","source":"FORM","format":"text"},{"code":"workDate","name":"补卡日期","source":"FORM","format":"date"},{"code":"correctionNo","name":"补卡单号","source":"FORM","format":"text"},{"code":"typeName","name":"补卡类型","source":"FORM","format":"text"},{"code":"punchTypeName","name":"打卡类型","source":"FORM","format":"text"},{"code":"punchTime","name":"补卡时间","source":"FORM","format":"text"},{"code":"reason","name":"补卡事由","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]',
   '{"appCode":"ehr","subjectKey":"employeeId","tables":[{"table":"ehr_employee","label":"员工档案","main":true,"mode":"MAIN_ROW"},{"table":"ehr_attendance_correction","fk":"employee_id","label":"补卡申请","main":false,"mode":"BIZ_ROW"}]}',
   '人事考勤', 'REGISTER', 22, 0, '2026-11-30 22:00:00', '2026-11-30 22:00:00', 'employeeId', 'DOC');

-- 2) 审批模板：一级审批（HR 直审语义）
INSERT IGNORE INTO `cfg_approval_template`
  (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2127050000000000001, 'ehr_correction_default', '补卡审批流程（HR 直审）', 'ehr', 'ehr.correction', '补卡', 1, 1,
   '人力资源中心负责人审批；通过后回写打卡流水并重算当日考勤', 0, '2026-11-30 22:00:00', '2026-11-30 22:00:00');

-- 3) 审批步骤
INSERT IGNORE INTO `cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`,
   `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
VALUES
  (2127050000000000011, 2127050000000000001, 1, '人力资源中心审批', '', '', 'END', 0,
   '2026-11-30 22:00:00', '2026-11-30 22:00:00', NULL, '', 0, 'APPROVER', 24);

-- 4) 审批节点：人力资源中心负责人
INSERT IGNORE INTO `cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`,
   `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`,
   `created_at`, `updated_at`, `is_fallback`, `child_chain`)
VALUES
  (2127050000000000021, 2127050000000000001, 2127050000000000011, 1, '人力资源中心负责人', '', '',
   '[{"type":"ORG_LEADER_BY_NAME","code":"人力资源中心","levelOffset":0,"toRoot":false}]',
   'ANY', 0, 1, 'BLOCK', NULL, 0, '2026-11-30 22:00:00', '2026-11-30 22:00:00', 0, 0);

-- 5) 审批页面配置：页面为 1 列展示，sections[].columns 必须 = 1（span=1）
INSERT IGNORE INTO `cfg_approval_page`
  (`id`, `template_id`, `view`, `render_mode`, `config`, `route_path`, `version`, `deleted`, `created_at`, `updated_at`)
VALUES
  (2127050000000000031, 2127050000000000001, 'APPROVAL', 'SECTIONS',
   '{\n  "renderMode": "SECTIONS",\n  "width": "M",\n  "titleTpl": "{bizName} · {applicantName}",\n  "tipExpr": "",\n  "sections": [\n    {\n      "key": "correction",\n      "title": "补卡申请信息",\n      "columns": 1,\n      "emphasis": true,\n      "fields": [\n        {\n          "key": "ehr_employee.name",\n          "label": "姓名",\n          "source": "TABLE",\n          "format": "text"\n        },\n        {\n          "key": "ehr_employee.emp_no",\n          "label": "工号",\n          "source": "TABLE",\n          "format": "text"\n        },\n        {\n          "key": "workDate",\n          "label": "补卡日期",\n          "source": "FORM",\n          "format": "date"\n        },\n        {\n          "key": "correctionNo",\n          "label": "补卡单号",\n          "source": "FORM",\n          "format": "text"\n        },\n        {\n          "key": "typeName",\n          "label": "补卡类型",\n          "source": "FORM",\n          "format": "text"\n        },\n        {\n          "key": "punchTypeName",\n          "label": "打卡类型",\n          "source": "FORM",\n          "format": "text"\n        },\n        {\n          "key": "punchTime",\n          "label": "补卡时间",\n          "source": "FORM",\n          "format": "text"\n        },\n        {\n          "key": "reason",\n          "label": "补卡事由",\n          "source": "FORM",\n          "format": "text",\n          "span": 1\n        },\n        {\n          "key": "submitter",\n          "label": "提交人",\n          "source": "SYSTEM",\n          "format": "text"\n        }\n      ]\n    }\n  ],\n  "actions": [\n    "APPROVE",\n    "REJECT",\n    "TRANSFER",\n    "ADD_SIGN",\n    "VIEW_LOG"\n  ]\n}',
   '', 1, 0, '2026-11-30 22:00:00', '2026-11-30 22:00:00');

-- 6) 校验输出
SELECT 'biz_scene' label, COUNT(*) cnt FROM cfg_biz_scene WHERE biz_type = 'ehr.correction' AND deleted = 0
UNION ALL SELECT 'template', COUNT(*) FROM cfg_approval_template WHERE code = 'ehr_correction_default' AND deleted = 0
UNION ALL SELECT 'step', COUNT(*) FROM cfg_approval_step WHERE template_id = 2127050000000000001 AND deleted = 0
UNION ALL SELECT 'node', COUNT(*) FROM cfg_approval_node WHERE template_id = 2127050000000000001 AND deleted = 0
UNION ALL SELECT 'page', COUNT(*) FROM cfg_approval_page WHERE template_id = 2127050000000000001 AND deleted = 0;
