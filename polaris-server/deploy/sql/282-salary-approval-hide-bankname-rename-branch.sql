-- 282-salary-approval-hide-bankname-rename-branch.sql
-- 薪资档案审批详情：去掉显示银行代码(qdbc)的「开户行」字段(bankName)，把「支行」(bankBranch) 改名为「开户行」。
-- 与查看薪资档案抽屉口径一致；只改展示配置，form_schema 录入字典不动（编辑表单的开户行下拉仍可用）。
-- 历史单 form_data 仍保留 bankName 原值，仅不再展示；银行全称取 bankBranch。
-- 幂等：REPLACE 旧片段不存在时不变更，WHERE 再以旧片段限定，可重复执行。

START TRANSACTION;

-- 0) 备份当前配置
DROP TABLE IF EXISTS settings.cfg_salary_approval_bank_bak_20261214;
CREATE TABLE settings.cfg_salary_approval_bank_bak_20261214 AS
  SELECT id, 'page' AS cfg_type, config AS payload FROM settings.cfg_approval_page WHERE id = 2129170000000000031
  UNION ALL
  SELECT id, 'scene', field_schema FROM settings.cfg_biz_scene WHERE id = 9335;

-- 1) 审批页面展示配置：删除 bankName 项，bankBranch 标签 支行 -> 开户行
UPDATE settings.cfg_approval_page
SET config = REPLACE(
      REPLACE(config,
        '{"key":"bankBranch","label":"支行","source":"FORM","format":"text"}',
        '{"key":"bankBranch","label":"开户行","source":"FORM","format":"text"}'),
      '{"key":"bankName","label":"开户行","source":"FORM","format":"text"},',
      '')
WHERE id = 2129170000000000031 AND deleted = 0
  AND config LIKE '%"key":"bankName"%';

-- 2) 审批字段定义：删除 bankName 项，bankBranch 名称 支行 -> 开户行
UPDATE settings.cfg_biz_scene
SET field_schema = REPLACE(
      REPLACE(field_schema,
        '{"code":"bankBranch","name":"支行","source":"FORM","format":"text"}',
        '{"code":"bankBranch","name":"开户行","source":"FORM","format":"text"}'),
      '{"code":"bankName","name":"开户行","source":"FORM","format":"text"},',
      '')
WHERE id = 9335 AND deleted = 0
  AND field_schema LIKE '%"code":"bankName"%';

COMMIT;

-- 3) 验证：两处都不应再含 bankName，且 bankBranch 标签为开户行
SELECT 'page_bankName残留' k, COUNT(*) v FROM settings.cfg_approval_page WHERE id = 2129170000000000031 AND config LIKE '%bankName%'
UNION ALL SELECT 'page_bankBranch开户行', COUNT(*) FROM settings.cfg_approval_page WHERE id = 2129170000000000031 AND config LIKE '%"key":"bankBranch","label":"开户行"%'
UNION ALL SELECT 'scene_bankName残留', COUNT(*) FROM settings.cfg_biz_scene WHERE id = 9335 AND field_schema LIKE '%bankName%'
UNION ALL SELECT 'scene_bankBranch开户行', COUNT(*) FROM settings.cfg_biz_scene WHERE id = 9335 AND field_schema LIKE '%"code":"bankBranch","name":"开户行"%'
UNION ALL SELECT '备份行数', COUNT(*) FROM settings.cfg_salary_approval_bank_bak_20261214;
