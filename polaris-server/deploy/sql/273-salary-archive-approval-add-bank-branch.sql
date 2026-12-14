-- 273 薪资档案审批单补齐「支行」字段，与薪资档案查看抽屉字段一致
-- 背景：档案查看抽屉展示 工号/姓名/部门/五项薪资/生效日期/工资卡号/开户行/支行/审批信息，
--       而审批单(cfg_approval_page 31)与 field_schema(cfg_biz_scene 9335)缺 bankBranch。
-- 幂等：NOT LIKE 判定已存在则跳过；执行前备份两张配置表目标行。
-- 目标库：settings

USE settings;

CREATE TABLE IF NOT EXISTS bak_20261214_cfg_approval_page_bankbranch AS
  SELECT * FROM cfg_approval_page WHERE id = 2129170000000000031;
CREATE TABLE IF NOT EXISTS bak_20261214_cfg_biz_scene_bankbranch AS
  SELECT * FROM cfg_biz_scene WHERE id = 9335;

-- 审批页面渲染字段：在「开户行」后插入「支行」
UPDATE cfg_approval_page
SET config = REPLACE(
  config,
  '{"key":"bankName","label":"开户行","source":"FORM","format":"text"},{"key":"changeType"',
  '{"key":"bankName","label":"开户行","source":"FORM","format":"text"},{"key":"bankBranch","label":"支行","source":"FORM","format":"text"},{"key":"changeType"'
)
WHERE id = 2129170000000000031
  AND config LIKE '%"key":"bankName"%'
  AND config NOT LIKE '%"key":"bankBranch"%';

-- 场景字段 schema：同步补「支行」
UPDATE cfg_biz_scene
SET field_schema = REPLACE(
  field_schema,
  '{"code":"bankName","name":"开户行","source":"FORM","format":"text"},{"code":"changeType"',
  '{"code":"bankName","name":"开户行","source":"FORM","format":"text"},{"code":"bankBranch","name":"支行","source":"FORM","format":"text"},{"code":"changeType"'
)
WHERE id = 9335
  AND field_schema LIKE '%"code":"bankName"%'
  AND field_schema NOT LIKE '%"code":"bankBranch"%';

-- 验证：两个配置均应包含 bankBranch
SELECT 'approval_page bankBranch' AS chk,
       (config LIKE '%"key":"bankBranch"%') AS ok
  FROM cfg_approval_page WHERE id = 2129170000000000031
UNION ALL
SELECT 'biz_scene field bankBranch',
       (field_schema LIKE '%"code":"bankBranch"%')
  FROM cfg_biz_scene WHERE id = 9335;
