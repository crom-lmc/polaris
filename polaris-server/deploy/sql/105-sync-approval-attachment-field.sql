-- 105-sync-approval-attachment-field.sql
-- 审批页面配置补齐附件字段（配合 104 号附件补数）
-- 口径：业务页面有附件上传，审批单详情必须有同款附件字段；
--       统一追加 FORM 口径 {"key":"fileIds","label":"附件","source":"FORM","format":"attachment","span":1}
--       已有 attachment 字段的模板（9018/9019/9024/9029/9030）不动，避免重复展示。
-- 幂等：JSON_SEARCH 找不到 attachment 字段才追加；重复执行第二次为 0 行。
-- 执行：mysql --default-character-set=utf8mb4 < 105-sync-approval-attachment-field.sql

CREATE TABLE IF NOT EXISTS settings.bak_105_cfg_approval_page AS SELECT * FROM settings.cfg_approval_page;

START TRANSACTION;

UPDATE settings.cfg_approval_page
SET config = JSON_ARRAY_APPEND(
      config, '$.sections[0].fields',
      CAST('{"key":"fileIds","label":"附件","source":"FORM","format":"attachment","span":1}' AS JSON)),
    updated_at = NOW()
WHERE deleted = 0
  AND JSON_VALID(config)
  AND JSON_SEARCH(config, 'one', 'attachment', NULL, '$.sections[*].fields[*].format') IS NULL;

COMMIT;
