-- 付款计划两个审批模板的页面配置：字段与合同付款计划「查看详情」保持一致
-- 幂等：字典、场景业务点、数据表绑定模式、APPROVAL 页面配置都只补一次
-- 说明：付款场景主体是合同、单据是付款计划，MAIN_ROW 会按合同 ID 去付款计划表取不到行，
--       这里改成 BIZ_ROW（按本次付款计划 ID 取行），在途单因未冻结绑定也会立即按新口径渲染。

-- 1. 付款计划状态字典（详情里的 待申请 / 待审批 / 已审批待付 / 已入账 / 已付款 / 已驳回）
INSERT INTO settings.cfg_dict_type (id, code, name, app_code, remark, built_in, status, deleted)
SELECT (SELECT MAX(id) + 1 FROM settings.cfg_dict_type),
       'contract.payment_status', '付款计划状态', 'contract', '', 1, 1, 0
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_dict_type WHERE code = 'contract.payment_status'
);

SET @dict_item_base = (SELECT MAX(id) FROM settings.cfg_dict_item);
INSERT INTO settings.cfg_dict_item
    (id, type_code, value, label, sort, status, remark, built_in, deleted)
SELECT @dict_item_base + v.n, 'contract.payment_status', v.value, v.label, v.sort, 1, '', 1, 0
FROM (
    SELECT 1 AS n, 'WAITING' AS value, '待申请' AS label, 1 AS sort
    UNION ALL SELECT 2, 'PENDING', '待审批', 2
    UNION ALL SELECT 3, 'APPROVED', '已审批待付', 3
    UNION ALL SELECT 4, 'POSTED', '已入账', 4
    UNION ALL SELECT 5, 'PAID', '已付款', 5
    UNION ALL SELECT 6, 'REJECTED', '已驳回', 6
) v
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_dict_item i
    WHERE i.type_code = 'contract.payment_status' AND i.value = v.value
);

-- 2. 两个付款场景补业务点：付款阶段/状态配值来源，详情里显示中文而不是编码
UPDATE settings.cfg_biz_scene
SET form_schema = '[{"code":"no","name":"付款申请单号","dataType":"STRING","remark":""},{"code":"contract_no","name":"合同编号","dataType":"STRING","remark":""},{"code":"contractName","name":"合同名称","dataType":"STRING","remark":""},{"code":"stage","name":"付款阶段","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.payment_stage"}},{"code":"amount","name":"本期付款金额","dataType":"NUMBER","remark":""},{"code":"settled_amount","name":"累计结算金额","dataType":"NUMBER","remark":""},{"code":"due_date","name":"应付日期","dataType":"DATE","remark":""},{"code":"status","name":"付款状态","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.payment_status"}},{"code":"summary","name":"付款事由","dataType":"STRING","remark":""},{"code":"source_doc_no","name":"财务单据号","dataType":"STRING","remark":""},{"code":"voucher_no","name":"凭证号","dataType":"STRING","remark":""},{"code":"item_ids","name":"到货清单行","dataType":"STRING","remark":""}]'
WHERE biz_type IN ('contract.payment', 'contract.payment.senior')
  AND deleted = 0
  AND (form_schema IS NULL OR form_schema = '');

-- 3. 数据表绑定改为按本次单据 ID 取付款计划行（保留表名与显示名，只改 mode）
UPDATE settings.cfg_biz_scene
SET table_bindings = REPLACE(table_bindings, '"mode":"MAIN_ROW"', '"mode":"BIZ_ROW"')
WHERE biz_type IN ('contract.payment', 'contract.payment.senior')
  AND deleted = 0
  AND table_bindings LIKE '%contract_payment_plan%'
  AND table_bindings LIKE '%"mode":"MAIN_ROW"%';

-- 4. 两个模板写入同一份 APPROVAL 页面配置
SET @page_base = (SELECT MAX(id) FROM settings.cfg_approval_page);
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + t.id - 9021,
       t.id, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"payment","title":"付款计划信息","columns":2,"emphasis":true,"fields":[{"key":"contract_payment_plan.no","label":"付款申请单号","source":"TABLE","format":"text"},{"key":"contract_payment_plan.contract_no","label":"合同编号","source":"TABLE","format":"text"},{"key":"contractName","label":"合同名称","source":"ENTITY","format":"text"},{"key":"contract_payment_plan.stage","label":"付款阶段","source":"TABLE","format":"enum"},{"key":"contract_payment_plan.amount","label":"本期付款金额","source":"TABLE","format":"money"},{"key":"contract_payment_plan.settled_amount","label":"累计结算金额","source":"TABLE","format":"money"},{"key":"contract_payment_plan.due_date","label":"应付日期","source":"TABLE","format":"date"},{"key":"contract_payment_plan.status","label":"付款状态","source":"TABLE","format":"enum"},{"key":"contract_payment_plan.summary","label":"付款事由","source":"TABLE","format":"text"},{"key":"contract_payment_plan.source_doc_no","label":"财务单据号","source":"TABLE","format":"text"},{"key":"contract_payment_plan.voucher_no","label":"凭证号","source":"TABLE","format":"text"}]}],"actions":["APPROVE","REJECT"]}',
       '', 1, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
WHERE t.code IN ('contract_payment_default', 'contract_payment_senior')
  AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = t.id AND p.view = 'APPROVAL' AND p.deleted = 0
  );
