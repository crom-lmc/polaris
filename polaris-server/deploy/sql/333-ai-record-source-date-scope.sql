-- 2026-12-29 AI 业务单据检索：补齐关键业务源的业务日期列，避免「这个月 / 上个月」按 created_at 误判
-- 代码侧同时对未显式配置日期列的源以 created_at 兜底；本脚本仅显式修正语义更准确的业务日期列。
-- 幂等：备份一次后按 tpl_key 更新，可重复执行。

CREATE TABLE IF NOT EXISTS polaris_ai.bak_333_ai_business_record_source AS
SELECT * FROM polaris_ai.ai_business_record_source WHERE 1 = 0;
INSERT INTO polaris_ai.bak_333_ai_business_record_source
SELECT * FROM polaris_ai.ai_business_record_source WHERE deleted = 0;

UPDATE polaris_ai.ai_business_record_source
SET date_field = 'start_date', date_scope = 'RANGE', updated_at = NOW()
WHERE tpl_key = 'leave' AND deleted = 0;

UPDATE polaris_ai.ai_business_record_source
SET date_field = 'work_date', date_scope = 'RANGE', updated_at = NOW()
WHERE tpl_key = 'overtime' AND deleted = 0;

UPDATE polaris_ai.ai_business_record_source
SET date_field = 'work_date', date_scope = 'RANGE', updated_at = NOW()
WHERE tpl_key = 'patch' AND deleted = 0;

UPDATE polaris_ai.ai_business_record_source
SET date_field = 'start_time', date_scope = 'RANGE', updated_at = NOW()
WHERE tpl_key = 'meeting' AND deleted = 0;

UPDATE polaris_ai.ai_business_record_source
SET date_field = 'date', date_scope = 'RANGE', updated_at = NOW()
WHERE tpl_key = 'expense' AND deleted = 0;
