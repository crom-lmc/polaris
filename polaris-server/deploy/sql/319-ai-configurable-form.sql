-- 319 AI 单据模板配置化：支持字段类型/编码/选项与通用核对提交接口 configuration
-- 依赖：316-ai-init.sql、317-ai-draft-record.sql、318-ai-more-form-routes.sql

ALTER TABLE polaris_ai.ai_doc_template
  ADD COLUMN submit_method varchar(8) NOT NULL DEFAULT 'POST' COMMENT '通用表单提交方式：POST/PUT' AFTER form_title,
  ADD COLUMN submit_url varchar(255) NOT NULL DEFAULT '' COMMENT '平台内提交接口路径，仅允许 /api/ 开头' AFTER submit_method,
  ADD COLUMN submit_body_template text COMMENT '提交请求体 JSON 模板，支持 {{fieldKey}} 占位' AFTER submit_url;

UPDATE polaris_ai.ai_doc_template
SET submit_method = 'POST', submit_url = '', submit_body_template = NULL
WHERE submit_method IS NULL OR submit_method = '';
