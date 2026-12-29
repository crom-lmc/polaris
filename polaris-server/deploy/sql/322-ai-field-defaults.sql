-- 322: 单据模板字段支持配置默认值（与原业务表单默认一致，用户未指定时 AI 自动补齐）
-- 请假单原表单默认 startTime=09:00、endTime=18:00，避免「明天请年假」生成的时间字段为空
UPDATE polaris_ai.ai_doc_template
SET fields_schema = REPLACE(
  REPLACE(fields_schema,
    '{"label":"开始时间","type":"time","fieldKey":"startTime","required":true}',
    '{"label":"开始时间","type":"time","fieldKey":"startTime","defaultValue":"09:00","required":true}'),
  '{"label":"结束时间","type":"time","fieldKey":"endTime","required":true}',
  '{"label":"结束时间","type":"time","fieldKey":"endTime","defaultValue":"18:00","required":true}')
WHERE tpl_key = 'leave' AND deleted = 0;
