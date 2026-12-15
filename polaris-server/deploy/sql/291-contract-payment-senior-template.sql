-- 291 补齐「付款计划审批流程（超金额档位）」审批模板 contract.payment.senior
-- 背景：SQL 56 定义了 9023 模板、SQL 70 定义了页面，但线上该模板/步骤/节点/页面记录缺失
--       （scene 与 form_schema/table_bindings 都在，仅模板本体被清理），
--       导致本期金额超过升级线(5万)走 senior 场景时报 APPROVAL_TEMPLATE_NOT_FOUND(8201)。
-- 口径：部门负责人 → 财务中心负责人 → 总经理终审（与 SQL 56 原设计一致）。
--       页面配置完全复用线上 contract.payment（9022）的 default 配置，保证两个模板展示一致。
-- 幂等：固定 ID 段 9023/9143-9145/9253-9255/9063；先清后插；不改动场景注册与 form_schema。
-- 执行库：settings；MySQL 5.7 兼容；必须带 --default-character-set=utf8mb4。
SET NAMES utf8mb4;
USE settings;

-- ============================================================
-- 0) 备份现状（仅首次留痕）
-- ============================================================
CREATE TABLE IF NOT EXISTS bak_291_appr_template AS SELECT * FROM cfg_approval_template WHERE 1=0;
CREATE TABLE IF NOT EXISTS bak_291_appr_step      AS SELECT * FROM cfg_approval_step WHERE 1=0;
CREATE TABLE IF NOT EXISTS bak_291_appr_node      AS SELECT * FROM cfg_approval_node WHERE 1=0;
CREATE TABLE IF NOT EXISTS bak_291_appr_page      AS SELECT * FROM cfg_approval_page WHERE 1=0;
INSERT INTO bak_291_appr_template SELECT * FROM cfg_approval_template WHERE biz_type='contract.payment.senior' AND id<>9023;
INSERT INTO bak_291_appr_step      SELECT s.* FROM cfg_approval_step s WHERE s.template_id IN (SELECT id FROM cfg_approval_template WHERE biz_type='contract.payment.senior' AND id<>9023);
INSERT INTO bak_291_appr_node      SELECT n.* FROM cfg_approval_node n WHERE n.template_id IN (SELECT id FROM cfg_approval_template WHERE biz_type='contract.payment.senior' AND id<>9023);
INSERT INTO bak_291_appr_page      SELECT p.* FROM cfg_approval_page p WHERE p.template_id IN (SELECT id FROM cfg_approval_template WHERE biz_type='contract.payment.senior' AND id<>9023);

-- ============================================================
-- 1) 先清后插（幂等）
-- ============================================================
DELETE FROM cfg_approval_page WHERE template_id IN (9023);
DELETE FROM cfg_approval_node WHERE template_id IN (9023);
DELETE FROM cfg_approval_step WHERE template_id IN (9023);
DELETE FROM cfg_approval_template WHERE id=9023 OR (biz_type='contract.payment.senior' AND id<>9023);

INSERT INTO cfg_approval_template (id, code, name, app_code, biz_type, biz_name, enabled, version, remark, deleted, created_at, updated_at)
VALUES (9023, 'contract_payment_senior', '付款计划审批流程（超金额档位）', 'contract',
        'contract.payment.senior', '付款计划', 1, 1, '部门负责人 → 财务中心负责人 → 总经理终审', 0, NOW(), NOW());

INSERT INTO cfg_approval_step
 (id, template_id, seq, name, condition_expr, condition_desc, reject_action, deleted, created_at, updated_at, parent_node_id, branch_path, depth, ui_kind, sla_hours)
VALUES
 (9143, 9023, 1, '部门审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24),
 (9144, 9023, 2, '财务中心审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24),
 (9145, 9023, 3, '总经理终审', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 48);

INSERT INTO cfg_approval_node
 (id, template_id, step_id, seq, name, condition_expr, condition_desc, approvers, approve_mode, allow_self, skip_same, on_empty, timeout_hours, deleted, created_at, updated_at, is_fallback, child_chain)
VALUES
 (9253, 9023, 9143, 1, '部门负责人', '', '',
  '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]', 'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0),
 (9254, 9023, 9144, 2, '财务中心负责人', '', '',
  '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]', 'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0),
 (9255, 9023, 9145, 3, '总经理', '', '',
  '[{"type":"ORG_LEADER_BY_NAME","code":"晨星科技集团"}]', 'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0);

-- ============================================================
-- 2) 页面配置：与线上 default(9022) 完全一致
-- ============================================================
INSERT INTO cfg_approval_page
 (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT 9063, 9023, 'APPROVAL', 'SECTIONS', config, '', 1, 0, NOW(), NOW()
FROM cfg_approval_page
WHERE template_id=9022 AND view='APPROVAL' AND deleted=0
  AND NOT EXISTS (SELECT 1 FROM cfg_approval_page p WHERE p.template_id=9023 AND p.view='APPROVAL' AND p.deleted=0);

-- 兜底：若 default 页面也不存在，写入等价内联配置
INSERT INTO cfg_approval_page
 (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT 9063, 9023, 'APPROVAL', 'SECTIONS',
 '{"width":"M","actions":["APPROVE","REJECT"],"tipExpr":"","sections":[{"key":"payment","title":"付款计划信息","fields":[{"key":"contract_payment_plan.no","label":"付款申请单号","format":"text","source":"TABLE"},{"key":"contract_payment_plan.contract_no","label":"合同编号","format":"text","source":"TABLE"},{"key":"contractName","label":"合同名称","format":"text","source":"ENTITY"},{"key":"contract_payment_plan.stage","label":"付款阶段","format":"enum","source":"TABLE"},{"key":"contract_payment_plan.amount","label":"本期付款金额","format":"money","source":"TABLE"},{"key":"contract_payment_plan.settled_amount","label":"累计结算金额","format":"money","source":"TABLE"},{"key":"contract_payment_plan.due_date","label":"应付日期","format":"date","source":"TABLE"},{"key":"contract_payment_plan.status","label":"付款状态","format":"enum","source":"TABLE"},{"key":"contract_payment_plan.summary","label":"付款事由","format":"text","source":"TABLE"},{"key":"contract_payment_plan.source_doc_no","label":"财务单据号","format":"text","source":"TABLE"},{"key":"contract_payment_plan.voucher_no","label":"凭证号","format":"text","source":"TABLE"},{"key":"fileIds","span":1,"label":"附件","format":"attachment","source":"FORM"}],"columns":1,"emphasis":true}],"titleTpl":"","renderMode":"SECTIONS"}',
 '', 1, 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM cfg_approval_page p WHERE p.template_id=9023 AND p.view='APPROVAL' AND p.deleted=0);

-- ============================================================
-- 3) 校验
-- ============================================================
SELECT '=== senior 模板 ===' AS x;
SELECT id, code, biz_type, enabled, deleted FROM cfg_approval_template WHERE id=9023;
SELECT '=== 步骤/节点 ===' AS x;
SELECT s.seq, s.name AS step, n.name AS node, n.approvers
FROM cfg_approval_step s JOIN cfg_approval_node n ON n.step_id=s.id AND n.deleted=0
WHERE s.template_id=9023 AND s.deleted=0 ORDER BY s.seq;
SELECT '=== 页面配置 ===' AS x;
SELECT template_id, view, render_mode, JSON_LENGTH(JSON_EXTRACT(config,'$.sections[0].fields')) AS field_count
FROM cfg_approval_page WHERE template_id=9023 AND deleted=0;
SELECT '=== 全场景无模板残留(应为0) ===' AS x;
SELECT COUNT(*) AS cnt FROM cfg_biz_scene s
LEFT JOIN cfg_approval_template t ON t.biz_type=s.biz_type AND t.deleted=0
WHERE s.deleted=0 AND t.id IS NULL;
SELECT '291 contract payment senior template done' AS result;
