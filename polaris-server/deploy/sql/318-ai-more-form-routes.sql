-- 318: 补卡单 / 转正申请 / 会议室预定 模板对齐真实业务表单路由与字段 Schema，并启用
-- 执行前会自动备份 ai_doc_template 表

UPDATE `polaris_ai`.`ai_doc_template` SET
  `form_route` = 'https://polaris-ehr.laimengchao.site/attendance?tab=my&aiDraft=patch',
  `form_title` = '申请补卡',
  `form_system` = 'EHR · 考勤管理',
  `keywords` = '补卡,忘打卡,漏打卡,缺卡,忘了打卡,补上班卡,补下班卡',
  `fields_schema` = '[{"label":"补卡日期","type":"date","fieldKey":"workDate","required":true},{"label":"打卡类型","type":"select","fieldKey":"punchType","options":["上班卡","下班卡"],"required":true},{"label":"补卡时间","type":"datetime","fieldKey":"punchTime","required":true},{"label":"补卡事由","type":"textarea","fieldKey":"reason","required":true}]',
  `checks` = '["补卡日期、补卡时间与打卡类型须一致，缺卡记录由 EHR 校验","当月补卡次数上限与审批流由 EHR 校验","提交与审批仍走原有补卡流程"]',
  `enabled` = 1,
  `updated_at` = NOW()
WHERE `tpl_key` = 'patch' AND `deleted` = 0;

UPDATE `polaris_ai`.`ai_doc_template` SET
  `form_route` = 'https://polaris-ehr.laimengchao.site/my-regularize?aiDraft=regularize',
  `form_title` = '提交转正申请',
  `form_system` = 'EHR · 员工关系',
  `keywords` = '转正,试用期,转正申请,提前转正',
  `fields_schema` = '[{"label":"申请转正日期","type":"date","fieldKey":"regularizeDate","required":true},{"label":"试用期工作自评","type":"textarea","fieldKey":"selfReview"},{"label":"试用期工作业绩与成果","type":"textarea","fieldKey":"workSummary"},{"label":"转正申请理由","type":"textarea","fieldKey":"reason","required":true},{"label":"转正后的工作目标与计划","type":"textarea","fieldKey":"nextPlan"}]',
  `checks` = '["入职日期与试用期时长由 EHR 校验","预计转正日期仅供参考，以 HR 审批为准","提交与审批仍走原有转正流程"]',
  `enabled` = 1,
  `updated_at` = NOW()
WHERE `tpl_key` = 'regularize' AND `deleted` = 0;

UPDATE `polaris_ai`.`ai_doc_template` SET
  `app` = '会议管理',
  `form_route` = 'https://poraris-meeting.laimengchao.site/booking?aiDraft=meeting',
  `form_title` = '新建预定',
  `form_system` = '会议管理 · 会议室预定',
  `keywords` = '会议室,预定,订会议室,会务,会议室预定',
  `fields_schema` = '[{"label":"会议室","type":"text","fieldKey":"roomName","required":true,"note":"填写会议室名称，进入表单后按名称自动匹配"},{"label":"日期","type":"date","fieldKey":"date","required":true},{"label":"开始时间","type":"time","fieldKey":"startTime","required":true},{"label":"结束时间","type":"time","fieldKey":"endTime","required":true},{"label":"会议主题","type":"text","fieldKey":"title","required":true},{"label":"参会人数","type":"number","fieldKey":"attendeeCount"},{"label":"备注","type":"textarea","fieldKey":"remark"}]',
  `checks` = '["时段冲突、可预约天数与单次最长时长由会议服务实时校验","参会人由用户在表单中勾选","提交仍走原有预定流程"]',
  `enabled` = 1,
  `updated_at` = NOW()
WHERE `tpl_key` = 'meeting' AND `deleted` = 0;
