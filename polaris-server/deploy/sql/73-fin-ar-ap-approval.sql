-- 手工录入应收应付接入审批中心
-- 幂等：模板/步骤/节点/场景/页面/字典/埋点都只在缺失时补，重复执行不产生重复行。
-- 手工建单落 DRAFT，提交后按金额档位走 finance.ar_ap(.senior)，终审回调推进 APPROVED / DRAFT / REJECTED。
-- 内部自动建单（验收推应收 / internal receivables）仍直接 APPROVED，不受本脚本影响。

-- 1. 埋点：应收应付高级审批线（默认 5 万，与后端缺省一致）
SET @point_base = (SELECT MAX(id) FROM settings.cfg_embed_point);
INSERT INTO settings.cfg_embed_point
    (id, code, app_code, module, name, value, built_in, sort, deleted, created_at, updated_at)
SELECT @point_base + 1, 'finance.ar-ap.approval-amount', 'finance', '财务管理',
       '应收应付高级审批线', '50000', 1, 9, 0, NOW(), NOW()
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_embed_point p WHERE p.code = 'finance.ar-ap.approval-amount'
);

-- 2. 字典：应收应付类型（AR 应收 / AP 应付），用于审批详情 enum 翻译
SET @dict_type_base = (SELECT MAX(id) FROM settings.cfg_dict_type);
INSERT INTO settings.cfg_dict_type
    (id, code, name, app_code, remark, built_in, status, deleted, created_at, updated_at)
SELECT @dict_type_base + 1, 'finance.ar_ap_type', '应收应付类型', 'finance', '', 1, 1, 0, NOW(), NOW()
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_dict_type t WHERE t.code = 'finance.ar_ap_type'
);

SET @dict_item_base = (SELECT MAX(id) FROM settings.cfg_dict_item);
INSERT INTO settings.cfg_dict_item
    (id, type_code, value, label, sort, status, remark, built_in, deleted, created_at, updated_at)
SELECT @dict_item_base + v.n, 'finance.ar_ap_type', v.value, v.label, v.sort, 1, '', 1, 0, NOW(), NOW()
FROM (
    SELECT 1 AS n, 'AR' AS value, '应收' AS label, 1 AS sort
    UNION ALL SELECT 2, 'AP', '应付', 2
) v
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_dict_item i WHERE i.type_code = 'finance.ar_ap_type' AND i.value = v.value
);

-- 3. 审批模板：普通档（部门负责人 → 财务中心负责人）/ 超金额档（+ 总经理终审）
INSERT INTO settings.cfg_approval_template
    (id, code, name, app_code, biz_type, biz_name, enabled, version, remark, deleted, created_at, updated_at)
SELECT 9029, 'finance_ar_ap_default', '应收应付审批流程', 'finance', 'finance.ar_ap', '应收应付',
       1, 1, '部门负责人 → 财务中心负责人', 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_template t WHERE t.code = 'finance_ar_ap_default');
INSERT INTO settings.cfg_approval_template
    (id, code, name, app_code, biz_type, biz_name, enabled, version, remark, deleted, created_at, updated_at)
SELECT 9030, 'finance_ar_ap_senior', '应收应付审批流程（超金额档位）', 'finance', 'finance.ar_ap.senior', '应收应付',
       1, 1, '部门负责人 → 财务中心负责人 → 总经理终审', 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_template t WHERE t.code = 'finance_ar_ap_senior');

INSERT INTO settings.cfg_approval_step
    (id, template_id, seq, name, condition_expr, condition_desc, reject_action, deleted, created_at, updated_at,
     parent_node_id, branch_path, depth, ui_kind, sla_hours)
SELECT v.id, v.template_id, v.seq, v.name, '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24
FROM (
    SELECT 9206 AS id, 9029 AS template_id, 1 AS seq, '部门审批' AS name
    UNION ALL SELECT 9207, 9029, 2, '财务中心审批'
    UNION ALL SELECT 9208, 9030, 1, '部门审批'
    UNION ALL SELECT 9209, 9030, 2, '财务中心审批'
    UNION ALL SELECT 9210, 9030, 3, '总经理终审'
) v
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_step s WHERE s.id = v.id);

INSERT INTO settings.cfg_approval_node
    (id, template_id, step_id, seq, name, condition_expr, condition_desc, approvers, approve_mode,
     allow_self, skip_same, on_empty, timeout_hours, deleted, created_at, updated_at, is_fallback, child_chain)
SELECT v.id, v.template_id, v.step_id, v.seq, v.name, '', '', v.approvers, 'ANY', 0, 1, 'BLOCK',
       NULL, 0, NOW(), NOW(), 0, 0
FROM (
    SELECT 9306 AS id, 9029 AS template_id, 9206 AS step_id, 1 AS seq, '部门负责人' AS name,
           '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]' AS approvers
    UNION ALL SELECT 9307, 9029, 9207, 2, '财务中心负责人',
           '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]'
    UNION ALL SELECT 9308, 9030, 9208, 1, '部门负责人',
           '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]'
    UNION ALL SELECT 9309, 9030, 9209, 2, '财务中心负责人',
           '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]'
    UNION ALL SELECT 9310, 9030, 9210, 3, '总经理',
           '[{"type":"ORG_LEADER_BY_NAME","code":"晨星科技集团"}]'
) v
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_node n WHERE n.id = v.id);

-- 4. 业务场景：主体是应收应付单本身（DOC / MAIN_ROW），表单键与 buildApprovalStart.formData 对齐
SET @scene_base = (SELECT MAX(id) FROM settings.cfg_biz_scene);
INSERT INTO settings.cfg_biz_scene
    (id, app_code, biz_type, biz_name, form_schema, field_schema, table_bindings,
     perm_hint, source, sort, deleted, subject_field, biz_id_kind)
SELECT @scene_base + v.n, 'finance', v.biz_type, v.biz_name, v.form_schema, v.field_schema, v.table_bindings,
       '', 'REGISTER', v.sort, 0, 'arApId', 'DOC'
FROM (
    SELECT 1 AS n, 'finance.ar_ap' AS biz_type, '应收应付审批' AS biz_name, 60 AS sort,
           '[{"code":"arApId","name":"应收应付单","dataType":"STRING","remark":""},{"code":"no","name":"单据号","dataType":"STRING","remark":""},{"code":"type","name":"类型","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"finance.ar_ap_type"}},{"code":"party","name":"往来单位","dataType":"STRING","remark":""},{"code":"amount","name":"金额","dataType":"NUMBER","remark":""},{"code":"contractNo","name":"关联合同","dataType":"STRING","remark":""},{"code":"paymentPlanNo","name":"关联计划","dataType":"STRING","remark":""},{"code":"subject","name":"会计科目","dataType":"STRING","remark":""},{"code":"summary","name":"摘要","dataType":"STRING","remark":""},{"code":"invoiceNo","name":"发票号","dataType":"STRING","remark":""},{"code":"invoiceType","name":"发票类型","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"finance.invoice_type"}},{"code":"creditDays","name":"账期天数","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"finance.credit_period"}},{"code":"dueDate","name":"到期日","dataType":"DATE","remark":""},{"code":"date","name":"发生日期","dataType":"DATE","remark":""},{"code":"dept","name":"归属部门","dataType":"ORG","remark":""},{"code":"fileIds","name":"附件","dataType":"ATTACHMENT","remark":""}]' AS form_schema,
           '[{"code":"no","name":"单据号","source":"FORM","format":"text"},{"code":"type","name":"类型","source":"FORM","format":"enum"},{"code":"party","name":"往来单位","source":"FORM","format":"text"},{"code":"amount","name":"金额","source":"FORM","format":"money"},{"code":"contractNo","name":"关联合同","source":"FORM","format":"text"},{"code":"paymentPlanNo","name":"关联计划","source":"FORM","format":"text"},{"code":"subject","name":"会计科目","source":"FORM","format":"text"},{"code":"summary","name":"摘要","source":"FORM","format":"text"},{"code":"invoiceNo","name":"发票号","source":"FORM","format":"text"},{"code":"invoiceType","name":"发票类型","source":"FORM","format":"enum"},{"code":"creditDays","name":"账期天数","source":"FORM","format":"enum"},{"code":"dueDate","name":"到期日","source":"FORM","format":"date"},{"code":"date","name":"发生日期","source":"FORM","format":"date"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"fileIds","name":"附件","source":"FORM","format":"attachment"}]' AS field_schema,
           '{"appCode":"finance","subjectKey":"arApId","subjectField":"arApId","bizIdKind":"DOC","tables":[{"table":"fin_ar_ap","label":"应收应付单","main":true,"mode":"MAIN_ROW"}]}' AS table_bindings
    UNION ALL
    SELECT 2, 'finance.ar_ap.senior', '应收应付审批（超金额档位）', 61,
           '[{"code":"arApId","name":"应收应付单","dataType":"STRING","remark":""},{"code":"no","name":"单据号","dataType":"STRING","remark":""},{"code":"type","name":"类型","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"finance.ar_ap_type"}},{"code":"party","name":"往来单位","dataType":"STRING","remark":""},{"code":"amount","name":"金额","dataType":"NUMBER","remark":""},{"code":"contractNo","name":"关联合同","dataType":"STRING","remark":""},{"code":"paymentPlanNo","name":"关联计划","dataType":"STRING","remark":""},{"code":"subject","name":"会计科目","dataType":"STRING","remark":""},{"code":"summary","name":"摘要","dataType":"STRING","remark":""},{"code":"invoiceNo","name":"发票号","dataType":"STRING","remark":""},{"code":"invoiceType","name":"发票类型","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"finance.invoice_type"}},{"code":"creditDays","name":"账期天数","dataType":"DICT","remark":"","valueSource":{"kind":"DICT","dictType":"finance.credit_period"}},{"code":"dueDate","name":"到期日","dataType":"DATE","remark":""},{"code":"date","name":"发生日期","dataType":"DATE","remark":""},{"code":"dept","name":"归属部门","dataType":"ORG","remark":""},{"code":"fileIds","name":"附件","dataType":"ATTACHMENT","remark":""}]',
           '[{"code":"no","name":"单据号","source":"FORM","format":"text"},{"code":"type","name":"类型","source":"FORM","format":"enum"},{"code":"party","name":"往来单位","source":"FORM","format":"text"},{"code":"amount","name":"金额","source":"FORM","format":"money"},{"code":"contractNo","name":"关联合同","source":"FORM","format":"text"},{"code":"paymentPlanNo","name":"关联计划","source":"FORM","format":"text"},{"code":"subject","name":"会计科目","source":"FORM","format":"text"},{"code":"summary","name":"摘要","source":"FORM","format":"text"},{"code":"invoiceNo","name":"发票号","source":"FORM","format":"text"},{"code":"invoiceType","name":"发票类型","source":"FORM","format":"enum"},{"code":"creditDays","name":"账期天数","source":"FORM","format":"enum"},{"code":"dueDate","name":"到期日","source":"FORM","format":"date"},{"code":"date","name":"发生日期","source":"FORM","format":"date"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"fileIds","name":"附件","source":"FORM","format":"attachment"}]',
           '{"appCode":"finance","subjectKey":"arApId","subjectField":"arApId","bizIdKind":"DOC","tables":[{"table":"fin_ar_ap","label":"应收应付单","main":true,"mode":"MAIN_ROW"}]}'
) v
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_biz_scene s WHERE s.biz_type = v.biz_type
);

-- 5. 审批详情页面配置：原页面是 1 列抽屉，审批单 sections.columns = 1，字段 span 均为 1
SET @page_base = (SELECT MAX(id) FROM settings.cfg_approval_page);
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + t.id - 9000, t.id, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"summary","title":"应收应付信息","columns":1,"emphasis":true,"fields":[{"key":"no","label":"单据号","source":"FORM","format":"text","span":1},{"key":"type","label":"类型","source":"FORM","format":"enum","span":1},{"key":"party","label":"往来单位","source":"FORM","format":"text","span":1},{"key":"amount","label":"金额","source":"FORM","format":"money","span":1},{"key":"contractNo","label":"关联合同","source":"FORM","format":"text","span":1},{"key":"paymentPlanNo","label":"关联计划","source":"FORM","format":"text","span":1},{"key":"subject","label":"会计科目","source":"FORM","format":"text","span":1},{"key":"summary","label":"摘要","source":"FORM","format":"text","span":1},{"key":"invoiceNo","label":"发票号","source":"FORM","format":"text","span":1},{"key":"invoiceType","label":"发票类型","source":"FORM","format":"enum","span":1},{"key":"creditDays","label":"账期天数","source":"FORM","format":"enum","span":1},{"key":"dueDate","label":"到期日","source":"FORM","format":"date","span":1},{"key":"date","label":"发生日期","source":"FORM","format":"date","span":1},{"key":"dept","label":"归属部门","source":"FORM","format":"text","span":1},{"key":"fileIds","label":"附件","source":"FORM","format":"attachment","span":1},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text","span":1}]}],"actions":["APPROVE","REJECT"]}',
       '', 1, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
WHERE t.code IN ('finance_ar_ap_default', 'finance_ar_ap_senior') AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = t.id AND p.view = 'APPROVAL' AND p.deleted = 0
  );
