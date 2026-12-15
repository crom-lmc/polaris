-- 289 补齐「服务工单审批（采购升级）」审批模板
-- 背景：SQL 141 注册了场景 service.ticket.approve.senior（id=9323），但模板/步骤/节点/页面
--       记录在线上缺失（被清理），导致发起审批报 APPROVAL_TEMPLATE_NOT_FOUND
--       （前端「审批模板」页顶部红条：该业务场景未配置审批模板）。
-- 本脚本幂等：固定 ID 段 212923000000000000X；先清后插；字典用 INSERT IGNORE。
-- 审批链：部门负责人 → 财务中心负责人（与模板名「采购升级」及 SQL 141 原设计一致）。
-- 页面字段：与工单业务「查看」一致；FORM 取发起快照字段，TABLE 取 svc_ticket 真实行补全部业务字段。
-- 值域翻译：category/urgency/itemCode/kind 用 settings 字典（form_schema.valueSource）。
-- 执行库：settings；MySQL 5.7 兼容。
SET NAMES utf8mb4;
USE settings;

-- ============================================================
-- 0) 备份（幂等：结构空表 + 仅首次插入当前状态）
-- ============================================================
CREATE TABLE IF NOT EXISTS bak_289_appr_template AS SELECT * FROM cfg_approval_template WHERE 1=0;
CREATE TABLE IF NOT EXISTS bak_289_appr_step      AS SELECT * FROM cfg_approval_step WHERE 1=0;
CREATE TABLE IF NOT EXISTS bak_289_appr_node      AS SELECT * FROM cfg_approval_node WHERE 1=0;
CREATE TABLE IF NOT EXISTS bak_289_appr_page      AS SELECT * FROM cfg_approval_page WHERE 1=0;
INSERT INTO bak_289_appr_template SELECT * FROM cfg_approval_template WHERE biz_type='service.ticket.approve.senior' AND id NOT BETWEEN 2129230000000000001 AND 2129230000000000031;
INSERT INTO bak_289_appr_step      SELECT s.* FROM cfg_approval_step s WHERE s.template_id IN (SELECT id FROM cfg_approval_template WHERE biz_type='service.ticket.approve.senior' AND id NOT BETWEEN 2129230000000000001 AND 2129230000000000031);
INSERT INTO bak_289_appr_node      SELECT n.* FROM cfg_approval_node n WHERE n.template_id IN (SELECT id FROM cfg_approval_template WHERE biz_type='service.ticket.approve.senior' AND id NOT BETWEEN 2129230000000000001 AND 2129230000000000031);
INSERT INTO bak_289_appr_page      SELECT p.* FROM cfg_approval_page p WHERE p.template_id IN (SELECT id FROM cfg_approval_template WHERE biz_type='service.ticket.approve.senior' AND id NOT BETWEEN 2129230000000000001 AND 2129230000000000031);

-- ============================================================
-- 1) 事项类型(kind)字典：业务前端内联枚举，审批详情要显示中文需入字典
-- ============================================================
INSERT IGNORE INTO cfg_dict_type (id, code, name, app_code, remark, built_in, status, deleted, created_at, updated_at)
VALUES (2129230000000000401, 'service.kind', '工单事项类型', 'service', '服务/低值易耗品/资产领用/资产维修/采购申请', 0, 1, 0, NOW(), NOW());
INSERT IGNORE INTO cfg_dict_item (id, type_code, value, label, sort, status, built_in, deleted, created_at, updated_at) VALUES
  (2129230000000000411,'service.kind','service','标准服务',1,1,0,0,NOW(),NOW()),
  (2129230000000000412,'service.kind','consumable','低值易耗品',2,1,0,0,NOW(),NOW()),
  (2129230000000000413,'service.kind','asset-use','资产领用',3,1,0,0,NOW(),NOW()),
  (2129230000000000414,'service.kind','asset-repair','资产维修',4,1,0,0,NOW(),NOW()),
  (2129230000000000415,'service.kind','purchase','采购申请',5,1,0,0,NOW(),NOW());

-- ============================================================
-- 2) 场景 form_schema：补 valueSource（字典翻译）+ description 等业务字段
--    （form_schema 只用于「审批详情中文翻译」，FORM 展示字段仍以页面 config 为准）
-- ============================================================
UPDATE cfg_biz_scene
SET form_schema = '[{"code":"ticketId","name":"工单","dataType":"STRING"},{"code":"no","name":"工单号","dataType":"STRING"},{"code":"title","name":"标题","dataType":"STRING"},{"code":"category","name":"服务分类","dataType":"DICT","valueSource":{"kind":"DICT","dictType":"service.category"}},{"code":"itemCode","name":"服务事项","dataType":"DICT","valueSource":{"kind":"DICT","dictType":"service.item"}},{"code":"itemName","name":"事项名称","dataType":"STRING"},{"code":"kind","name":"事项类型","dataType":"DICT","valueSource":{"kind":"DICT","dictType":"service.kind"}},{"code":"urgency","name":"紧急程度","dataType":"DICT","valueSource":{"kind":"DICT","dictType":"service.urgency"}},{"code":"dept","name":"归属部门","dataType":"ORG"},{"code":"applicant","name":"申请人","dataType":"STRING"},{"code":"description","name":"问题描述","dataType":"STRING"},{"code":"fileIds","name":"附件","dataType":"ATTACHMENT"}]',
    updated_at = NOW()
WHERE id = 9323 AND biz_type = 'service.ticket.approve.senior' AND deleted = 0;

-- ============================================================
-- 3) 模板（先清后插，保证幂等）
-- ============================================================
DELETE FROM cfg_approval_page WHERE template_id IN (2129230000000000001, 9023);
DELETE FROM cfg_approval_node WHERE template_id IN (2129230000000000001, 9023);
DELETE FROM cfg_approval_step WHERE template_id IN (2129230000000000001, 9023);
DELETE FROM cfg_approval_template WHERE id IN (2129230000000000001, 9023) OR biz_type='service.ticket.approve.senior';

INSERT INTO cfg_approval_template (id, code, name, app_code, biz_type, biz_name, enabled, version, remark, deleted, created_at, updated_at)
VALUES (2129230000000000001, 'service_ticket_senior', '服务工单审批流程（采购升级）', 'service',
        'service.ticket.approve.senior', '服务工单', 1, 1, '部门负责人 → 财务中心负责人', 0, NOW(), NOW());

INSERT INTO cfg_approval_step (id, template_id, seq, name, condition_expr, condition_desc, reject_action, deleted, created_at, updated_at, parent_node_id, branch_path, depth, ui_kind, sla_hours) VALUES
  (2129230000000000011, 2129230000000000001, 1, '部门负责人审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24),
  (2129230000000000012, 2129230000000000001, 2, '财务中心负责人审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24);

INSERT INTO cfg_approval_node (id, template_id, step_id, seq, name, condition_expr, condition_desc, approvers, approve_mode, allow_self, skip_same, on_empty, timeout_hours, deleted, created_at, updated_at, is_fallback, child_chain) VALUES
  (2129230000000000021, 2129230000000000001, 2129230000000000011, 1, '部门负责人', '', '',
   '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0,"toRoot":false}]', 'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0),
  (2129230000000000022, 2129230000000000001, 2129230000000000012, 2, '财务中心负责人', '', '',
   '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心","levelOffset":0,"toRoot":false}]', 'ANY', 0, 1, 'BLOCK', NULL, 0, NOW(), NOW(), 0, 0);

-- ============================================================
-- 4) 页面配置：字段与工单业务查看一致
--    FORM  = 工单提交 formData 已含字段（no/title/itemCode/kind/urgency/dept）
--    TABLE = svc_ticket 真实行（category/item_name/description/applicant_name/dept_name/
--            file_ids/expect_date/handler_name/status），与业务「详情」抽屉同口径
--    SYSTEM= 提交人
-- ============================================================
INSERT INTO cfg_approval_page (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
VALUES (
  2129230000000000031, 2129230000000000001, 'APPROVAL', 'SECTIONS',
  '{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {applicantName}","tipExpr":"","sections":[{"key":"ticket","title":"工单信息","columns":2,"emphasis":true,"fields":[{"key":"no","label":"工单号","source":"FORM","format":"text"},{"key":"title","label":"标题","source":"FORM","format":"text"},{"key":"svc_ticket.category","label":"服务分类","source":"TABLE","format":"enum"},{"key":"itemCode","label":"服务事项","source":"FORM","format":"enum"},{"key":"svc_ticket.item_name","label":"事项名称","source":"TABLE","format":"text"},{"key":"kind","label":"事项类型","source":"FORM","format":"enum"},{"key":"urgency","label":"紧急程度","source":"FORM","format":"enum"},{"key":"svc_ticket.applicant_name","label":"申请人","source":"TABLE","format":"text"},{"key":"svc_ticket.dept_name","label":"申请部门","source":"TABLE","format":"text"},{"key":"svc_ticket.description","label":"问题描述","source":"TABLE","format":"text"},{"key":"svc_ticket.file_ids","label":"附件","source":"TABLE","format":"attachment"},{"key":"svc_ticket.expect_date","label":"期望完成","source":"TABLE","format":"date"},{"key":"svc_ticket.handler_name","label":"处理人","source":"TABLE","format":"text"},{"key":"svc_ticket.status","label":"工单状态","source":"TABLE","format":"enum"},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text"}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}',
  '', 1, 0, NOW(), NOW()
);

-- ============================================================
-- 5) 校验
-- ============================================================
SELECT '===模板===' AS x;
SELECT id, code, name, biz_type, enabled FROM cfg_approval_template WHERE id=2129230000000000001;
SELECT '===步骤/节点===' AS x;
SELECT s.seq, s.name, n.name AS node_name, n.approvers FROM cfg_approval_step s JOIN cfg_approval_node n ON n.step_id=s.id WHERE s.template_id=2129230000000000001 ORDER BY s.seq;
SELECT '===页面配置字段数===' AS x;
SELECT JSON_LENGTH(JSON_EXTRACT(config,'$.sections[0].fields')) AS field_count FROM cfg_approval_page WHERE template_id=2129230000000000001;
SELECT '===场景无模板残留(应为0)===' AS x;
SELECT COUNT(*) AS cnt FROM cfg_biz_scene s LEFT JOIN cfg_approval_template t ON t.biz_type=s.biz_type AND t.deleted=0 WHERE s.deleted=0 AND t.id IS NULL;
SELECT '289 service ticket senior template done' AS result;
