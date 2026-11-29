-- 收款计划 / 销售合同 / 项目档案 四类审批模板的页面配置 + 对应业务场景
-- 幂等：字典、场景、页面配置都只在缺失时补，重复执行不会产生重复行

-- 1. 字典：收款状态（销售方向文案不同）、项目类型、项目状态
SET @dict_type_base = (SELECT MAX(id) FROM settings.cfg_dict_type);
INSERT INTO settings.cfg_dict_type (id, code, name, app_code, remark, built_in, status, deleted)
SELECT @dict_type_base + v.n, v.code, v.name, 'contract', '', 1, 1, 0
FROM (
    SELECT 1 AS n, 'contract.receipt_status' AS code, '收款计划状态' AS name
    UNION ALL SELECT 2, 'contract.project_type', '项目类型'
    UNION ALL SELECT 3, 'contract.project_status', '项目状态'
) v
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_dict_type t WHERE t.code = v.code
);

SET @dict_item_base = (SELECT MAX(id) FROM settings.cfg_dict_item);
INSERT INTO settings.cfg_dict_item
    (id, type_code, value, label, sort, status, remark, built_in, deleted)
SELECT @dict_item_base + v.n, v.type_code, v.value, v.label, v.sort, 1, '', 1, 0
FROM (
    SELECT 1 AS n, 'contract.receipt_status' AS type_code, 'WAITING' AS value, '待申请' AS label, 1 AS sort
    UNION ALL SELECT 2, 'contract.receipt_status', 'PENDING', '待审批', 2
    UNION ALL SELECT 3, 'contract.receipt_status', 'APPROVED', '已审批待收', 3
    UNION ALL SELECT 4, 'contract.receipt_status', 'POSTED', '已入账', 4
    UNION ALL SELECT 5, 'contract.receipt_status', 'PAID', '已收款', 5
    UNION ALL SELECT 6, 'contract.receipt_status', 'REJECTED', '已驳回', 6
    UNION ALL SELECT 7, 'contract.project_type', 'SALES', '销售项目', 1
    UNION ALL SELECT 8, 'contract.project_type', 'PURCHASE', '采购项目', 2
    UNION ALL SELECT 9, 'contract.project_type', 'INTERNAL', '内部项目', 3
    UNION ALL SELECT 10, 'contract.project_status', 'DRAFT', '立项中', 1
    UNION ALL SELECT 11, 'contract.project_status', 'PENDING', '审批中', 2
    UNION ALL SELECT 12, 'contract.project_status', 'ACTIVE', '执行中', 3
    UNION ALL SELECT 13, 'contract.project_status', 'PAUSED', '已暂停', 4
    UNION ALL SELECT 14, 'contract.project_status', 'CLOSED', '已结项', 5
    UNION ALL SELECT 15, 'contract.project_status', 'CANCELLED', '已取消', 6
) v
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_dict_item i
    WHERE i.type_code = v.type_code AND i.value = v.value
);

-- 2. 业务场景：收款（主体是合同、单据是收款计划，用 BIZ_ROW 按收款计划 ID 取行）
--    销售合同沿用采购合同的绑定口径，项目档案按项目 ID 取行。
SET @scene_base = (SELECT MAX(id) FROM settings.cfg_biz_scene);
-- 先取出来，避免 INSERT 的目标表同时出现在子查询里（MySQL 5.7 会报 1093）
SET @purchase_form = (SELECT form_schema FROM settings.cfg_biz_scene
                      WHERE biz_type = 'contract.purchase' AND deleted = 0);
SET @purchase_fields = (SELECT field_schema FROM settings.cfg_biz_scene
                        WHERE biz_type = 'contract.purchase' AND deleted = 0);
INSERT INTO settings.cfg_biz_scene
    (id, app_code, biz_type, biz_name, form_schema, field_schema, table_bindings,
     perm_hint, source, sort, deleted, subject_field, biz_id_kind)
SELECT @scene_base + v.n, 'contract', v.biz_type, v.biz_name,
       v.form_schema, v.field_schema, v.table_bindings,
       '', 'REGISTER', v.sort, 0, v.subject_field, v.biz_id_kind
FROM (
    SELECT 1 AS n, 'contract.receipt' AS biz_type, '收款计划申请' AS biz_name,
           '[{"code":"no","name":"收款申请单号","dataType":"STRING","remark":""},{"code":"contract_no","name":"合同编号","dataType":"STRING","remark":""},{"code":"contractName","name":"合同名称","dataType":"STRING","remark":""},{"code":"stage","name":"收款阶段","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.payment_stage"}},{"code":"amount","name":"本期收款金额","dataType":"NUMBER","remark":""},{"code":"settled_amount","name":"累计结算金额","dataType":"NUMBER","remark":""},{"code":"due_date","name":"应收日期","dataType":"DATE","remark":""},{"code":"status","name":"收款状态","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.receipt_status"}},{"code":"summary","name":"收款事由","dataType":"STRING","remark":""},{"code":"source_doc_no","name":"财务单据号","dataType":"STRING","remark":""},{"code":"voucher_no","name":"凭证号","dataType":"STRING","remark":""},{"code":"item_ids","name":"到货清单行","dataType":"STRING","remark":""}]' AS form_schema,
           '[{"code":"paymentId","name":"收款计划","source":"FORM","format":"text"},{"code":"contractNo","name":"合同编号","source":"FORM","format":"text"},{"code":"contractName","name":"合同名称","source":"FORM","format":"text"},{"code":"amount","name":"本期收款金额","source":"FORM","format":"text"},{"code":"stage","name":"收款阶段","source":"FORM","format":"text"},{"code":"dueDate","name":"应收日期","source":"FORM","format":"date"}]' AS field_schema,
           '{"appCode":"contract","subjectKey":"","bizIdKind":"SUBJECT","tables":[{"table":"contract_payment_plan","label":"合同收款计划","main":true,"mode":"BIZ_ROW"}]}' AS table_bindings,
           30 AS sort, CAST(NULL AS CHAR) AS subject_field, 'SUBJECT' AS biz_id_kind
    UNION ALL
    SELECT 2, 'contract.receipt.senior', '收款计划审批（超金额档位）',
           '[{"code":"no","name":"收款申请单号","dataType":"STRING","remark":""},{"code":"contract_no","name":"合同编号","dataType":"STRING","remark":""},{"code":"contractName","name":"合同名称","dataType":"STRING","remark":""},{"code":"stage","name":"收款阶段","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.payment_stage"}},{"code":"amount","name":"本期收款金额","dataType":"NUMBER","remark":""},{"code":"settled_amount","name":"累计结算金额","dataType":"NUMBER","remark":""},{"code":"due_date","name":"应收日期","dataType":"DATE","remark":""},{"code":"status","name":"收款状态","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.receipt_status"}},{"code":"summary","name":"收款事由","dataType":"STRING","remark":""},{"code":"source_doc_no","name":"财务单据号","dataType":"STRING","remark":""},{"code":"voucher_no","name":"凭证号","dataType":"STRING","remark":""},{"code":"item_ids","name":"到货清单行","dataType":"STRING","remark":""}]',
           '[{"code":"paymentId","name":"收款计划","source":"FORM","format":"text"},{"code":"contractNo","name":"合同编号","source":"FORM","format":"text"},{"code":"contractName","name":"合同名称","source":"FORM","format":"text"},{"code":"amount","name":"本期收款金额","source":"FORM","format":"text"},{"code":"stage","name":"收款阶段","source":"FORM","format":"text"},{"code":"dueDate","name":"应收日期","source":"FORM","format":"date"}]',
           '{"appCode":"contract","subjectKey":"","bizIdKind":"SUBJECT","tables":[{"table":"contract_payment_plan","label":"合同收款计划","main":true,"mode":"BIZ_ROW"}]}',
           31, NULL, 'SUBJECT'
    UNION ALL
    SELECT 3, 'contract.sales', '销售合同',
           @purchase_form, @purchase_fields,
           '{"appCode":"contract","subjectKey":"contractId","subjectField":"contractId","bizIdKind":"DOC","tables":[{"table":"contract_header","label":"销售合同","main":true,"mode":"MAIN_ROW"},{"table":"contract_item","fk":"contract_no","label":"合同清单（金额唯一来源）","main":false,"mode":"FK_LIST"},{"table":"contract_payment_term","fk":"contract_no","label":"合同付款节点（建合同时配置，比例合计100%）","main":false,"mode":"FK_LIST"}]}',
           40, 'contractId', 'DOC'
    UNION ALL
    SELECT 4, 'contract.project', '项目档案',
           '[{"code":"code","name":"项目编码","dataType":"STRING","remark":""},{"code":"name","name":"项目名称","dataType":"STRING","remark":""},{"code":"type","name":"项目类型","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.project_type"}},{"code":"status","name":"项目状态","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"contract.project_status"}},{"code":"owner","name":"负责人","dataType":"STRING","remark":""},{"code":"start_date","name":"开始日期","dataType":"DATE","remark":""},{"code":"end_date","name":"结束日期","dataType":"DATE","remark":""},{"code":"remark","name":"备注","dataType":"STRING","remark":""},{"code":"cost_center_code","name":"成本中心","dataType":"STRING","remark":""},{"code":"team_code","name":"项目组","dataType":"STRING","remark":""},{"code":"org_code","name":"归属组织","dataType":"STRING","remark":""},{"code":"budget_amount","name":"项目预算","dataType":"NUMBER","remark":""}]',
           '[{"code":"projectId","name":"项目","source":"FORM","format":"text"},{"code":"code","name":"项目编码","source":"FORM","format":"text"},{"code":"name","name":"项目名称","source":"FORM","format":"text"},{"code":"owner","name":"负责人","source":"FORM","format":"text"},{"code":"budgetAmount","name":"项目预算","source":"FORM","format":"text"}]',
           '{"appCode":"contract","subjectKey":"projectId","subjectField":"projectId","bizIdKind":"DOC","tables":[{"table":"contract_project","label":"项目档案","main":true,"mode":"MAIN_ROW"}]}',
           50, 'projectId', 'DOC'
) v
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_biz_scene s WHERE s.biz_type = v.biz_type
);

-- 3. 页面配置
SET @page_base = (SELECT MAX(id) FROM settings.cfg_approval_page);

-- 3.1 收款计划（default 与 senior 同款，字段与收款申请详情一致）
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + 1, t.id, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"receipt","title":"收款计划信息","columns":2,"emphasis":true,"fields":[{"key":"contract_payment_plan.no","label":"收款申请单号","source":"TABLE","format":"text"},{"key":"contract_payment_plan.contract_no","label":"合同编号","source":"TABLE","format":"text"},{"key":"contractName","label":"合同名称","source":"ENTITY","format":"text"},{"key":"contract_payment_plan.stage","label":"收款阶段","source":"TABLE","format":"enum"},{"key":"contract_payment_plan.amount","label":"本期收款金额","source":"TABLE","format":"money"},{"key":"contract_payment_plan.settled_amount","label":"累计结算金额","source":"TABLE","format":"money"},{"key":"contract_payment_plan.due_date","label":"应收日期","source":"TABLE","format":"date"},{"key":"contract_payment_plan.status","label":"收款状态","source":"TABLE","format":"enum"},{"key":"contract_payment_plan.summary","label":"收款事由","source":"TABLE","format":"text"},{"key":"contract_payment_plan.source_doc_no","label":"财务单据号","source":"TABLE","format":"text"},{"key":"contract_payment_plan.voucher_no","label":"凭证号","source":"TABLE","format":"text"}]}],"actions":["APPROVE","REJECT"]}',
       '', 1, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
WHERE t.code = 'contract_receipt_default' AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = t.id AND p.view = 'APPROVAL' AND p.deleted = 0
  );

INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + 2, t.id, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"receipt","title":"收款计划信息","columns":2,"emphasis":true,"fields":[{"key":"contract_payment_plan.no","label":"收款申请单号","source":"TABLE","format":"text"},{"key":"contract_payment_plan.contract_no","label":"合同编号","source":"TABLE","format":"text"},{"key":"contractName","label":"合同名称","source":"ENTITY","format":"text"},{"key":"contract_payment_plan.stage","label":"收款阶段","source":"TABLE","format":"enum"},{"key":"contract_payment_plan.amount","label":"本期收款金额","source":"TABLE","format":"money"},{"key":"contract_payment_plan.settled_amount","label":"累计结算金额","source":"TABLE","format":"money"},{"key":"contract_payment_plan.due_date","label":"应收日期","source":"TABLE","format":"date"},{"key":"contract_payment_plan.status","label":"收款状态","source":"TABLE","format":"enum"},{"key":"contract_payment_plan.summary","label":"收款事由","source":"TABLE","format":"text"},{"key":"contract_payment_plan.source_doc_no","label":"财务单据号","source":"TABLE","format":"text"},{"key":"contract_payment_plan.voucher_no","label":"凭证号","source":"TABLE","format":"text"}]}],"actions":["APPROVE","REJECT"]}',
       '', 1, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
WHERE t.code = 'contract_receipt_senior' AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = t.id AND p.view = 'APPROVAL' AND p.deleted = 0
  );

-- 3.2 销售合同：与采购合同详情页同款，直接复用采购模板的 APPROVAL 配置
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + 3, t.id, p.view, p.render_mode, p.config, p.route_path, p.version, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
JOIN settings.cfg_approval_page p
  ON p.template_id = (SELECT id FROM settings.cfg_approval_template
                      WHERE code = 'contract_purchase_default' AND deleted = 0)
 AND p.view = 'APPROVAL' AND p.deleted = 0
WHERE t.code = 'contract_sales_default' AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page x
      WHERE x.template_id = t.id AND x.view = 'APPROVAL' AND x.deleted = 0
  );

-- 3.3 项目档案：字段对齐「项目档案详情」中来自 contract_project 表的部分
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + 4, t.id, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"project","title":"项目档案信息","columns":2,"emphasis":true,"fields":[{"key":"contract_project.code","label":"项目编码","source":"TABLE","format":"text"},{"key":"contract_project.name","label":"项目名称","source":"TABLE","format":"text"},{"key":"contract_project.type","label":"项目类型","source":"TABLE","format":"enum"},{"key":"contract_project.status","label":"项目状态","source":"TABLE","format":"enum"},{"key":"contract_project.owner","label":"负责人","source":"TABLE","format":"text"},{"key":"contract_project.start_date","label":"开始日期","source":"TABLE","format":"date"},{"key":"contract_project.end_date","label":"结束日期","source":"TABLE","format":"date"},{"key":"contract_project.cost_center_code","label":"成本中心（公司主体）","source":"TABLE","format":"text"},{"key":"contract_project.team_code","label":"关联组织项目组","source":"TABLE","format":"text"},{"key":"contract_project.org_code","label":"归属组织 orgCode","source":"TABLE","format":"text"},{"key":"contract_project.budget_amount","label":"项目预算","source":"TABLE","format":"money"},{"key":"contract_project.remark","label":"备注","source":"TABLE","format":"text"}]}],"actions":["APPROVE","REJECT"]}',
       '', 1, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
WHERE t.code = 'contract_project_default' AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = t.id AND p.view = 'APPROVAL' AND p.deleted = 0
  );
