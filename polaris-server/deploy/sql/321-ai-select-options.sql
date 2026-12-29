-- 321: AI 草稿下拉选项支持（字典 / 人员 / 部门 / 会议室动态来源）
-- 字段 Schema 新增 optionsSource；后端按来源实时从业务库只读加载选项，
-- AI 抽取结果归一到合法展示名，前端下拉可搜索并映射回业务编码提交。
-- 新增单据如需人员/部门下拉，只需在管理端把字段 type 设为 select、
-- optionsSource 填 employees / departments / dict:xxx，无需写代码。

UPDATE `polaris_ai`.`ai_doc_template`
SET `fields_schema` = '[{"label":"报销类型","type":"select","fieldKey":"expenseType","optionsSource":"dict:finance.expense_type","options":["差旅费","办公费","业务招待费","培训费","其他费用"],"required":true},{"label":"金额","type":"number","fieldKey":"amount","required":true},{"label":"费用事由","type":"textarea","fieldKey":"reason","required":true},{"label":"发票类型","type":"select","fieldKey":"invoiceType","optionsSource":"dict:finance.invoice_type","required":false},{"label":"税率","type":"select","fieldKey":"taxRate","optionsSource":"dict:finance.tax_rate","required":false}]',
    `updated_at` = NOW()
WHERE `tpl_key` = 'expense' AND `deleted` = 0;

-- 示例：如需在任意模板中启用人员/部门下拉，按如下方式配置即可（按需执行）：
-- UPDATE `polaris_ai`.`ai_doc_template`
-- SET `fields_schema` = '[{"label":"申请人","type":"select","fieldKey":"applicantId","optionsSource":"employees","required":true},{"label":"归属部门","type":"select","fieldKey":"deptCode","optionsSource":"departments","required":true}]'
-- WHERE `tpl_key` = 'your_new_template' AND `deleted` = 0;
