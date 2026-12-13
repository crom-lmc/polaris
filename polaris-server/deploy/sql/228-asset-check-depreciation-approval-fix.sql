-- 228 盘点/折旧审批模板修正（2026-12-13）
-- 背景：226 使用的模板/步骤/节点/biz_scene 固定 ID（9027/9028/9149-9151/9261-9263/9327-9328）
--       与合同等域已有数据冲突，INSERT IGNORE 被跳过，导致 asset.check.approve / asset.depreciation.approve
--       模板未落库。参照 190 脚本做法改用不冲突的雪花 ID 段重建，按 biz_type 幂等（已存在则跳过）。
-- 依赖：先执行 226。

-- ---------- 审批模板 ----------
INSERT INTO `settings`.`cfg_approval_template`
  (`id`,`code`,`name`,`app_code`,`biz_type`,`biz_name`,`enabled`,`version`,`remark`,`deleted`,`created_at`,`updated_at`)
SELECT 2128905900000000003,'asset_check_default','资产盘点审批流程','asset','asset.check.approve','资产盘点',1,1,'部门负责人审批',0,NOW(),NOW()
WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_template` t WHERE t.`biz_type`='asset.check.approve' AND t.`deleted`=0);
INSERT INTO `settings`.`cfg_approval_template`
  (`id`,`code`,`name`,`app_code`,`biz_type`,`biz_name`,`enabled`,`version`,`remark`,`deleted`,`created_at`,`updated_at`)
SELECT 2128905900000000004,'asset_depreciation_default','资产折旧审批流程','asset','asset.depreciation.approve','资产折旧',1,1,'部门负责人 → 财务中心负责人',0,NOW(),NOW()
WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_template` t WHERE t.`biz_type`='asset.depreciation.approve' AND t.`deleted`=0);

SET @check_tpl = (SELECT id FROM settings.cfg_approval_template WHERE biz_type='asset.check.approve' AND deleted=0);
SET @dep_tpl  = (SELECT id FROM settings.cfg_approval_template WHERE biz_type='asset.depreciation.approve' AND deleted=0);

-- ---------- 审批步骤 ----------
INSERT INTO `settings`.`cfg_approval_step`
  (`id`,`template_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`reject_action`,`deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`,`ui_kind`,`sla_hours`)
SELECT 2128905900000000101,@check_tpl,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24
WHERE @check_tpl IS NOT NULL AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_step s WHERE s.template_id=@check_tpl AND s.deleted=0);
INSERT INTO `settings`.`cfg_approval_step`
  (`id`,`template_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`reject_action`,`deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`,`ui_kind`,`sla_hours`)
SELECT 2128905900000000102,@dep_tpl,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24
WHERE @dep_tpl IS NOT NULL AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_step s WHERE s.template_id=@dep_tpl AND s.deleted=0);
INSERT INTO `settings`.`cfg_approval_step`
  (`id`,`template_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`reject_action`,`deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`,`ui_kind`,`sla_hours`)
SELECT 2128905900000000103,@dep_tpl,2,'财务中心审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24
WHERE @dep_tpl IS NOT NULL AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_step s WHERE s.template_id=@dep_tpl AND s.seq=2 AND s.deleted=0);

SET @check_step = (SELECT id FROM settings.cfg_approval_step WHERE template_id=@check_tpl AND seq=1 AND deleted=0);
SET @dep_step1  = (SELECT id FROM settings.cfg_approval_step WHERE template_id=@dep_tpl AND seq=1 AND deleted=0);
SET @dep_step2  = (SELECT id FROM settings.cfg_approval_step WHERE template_id=@dep_tpl AND seq=2 AND deleted=0);

-- ---------- 审批节点 ----------
INSERT INTO `settings`.`cfg_approval_node`
  (`id`,`template_id`,`step_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`approvers`,`approve_mode`,`allow_self`,`skip_same`,`on_empty`,`timeout_hours`,`deleted`,`created_at`,`updated_at`,`is_fallback`,`child_chain`)
SELECT 2128905900000000201,@check_tpl,@check_step,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0
WHERE @check_step IS NOT NULL AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_node n WHERE n.step_id=@check_step AND n.deleted=0);
INSERT INTO `settings`.`cfg_approval_node`
  (`id`,`template_id`,`step_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`approvers`,`approve_mode`,`allow_self`,`skip_same`,`on_empty`,`timeout_hours`,`deleted`,`created_at`,`updated_at`,`is_fallback`,`child_chain`)
SELECT 2128905900000000202,@dep_tpl,@dep_step1,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0
WHERE @dep_step1 IS NOT NULL AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_node n WHERE n.step_id=@dep_step1 AND n.deleted=0);
INSERT INTO `settings`.`cfg_approval_node`
  (`id`,`template_id`,`step_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`approvers`,`approve_mode`,`allow_self`,`skip_same`,`on_empty`,`timeout_hours`,`deleted`,`created_at`,`updated_at`,`is_fallback`,`child_chain`)
SELECT 2128905900000000203,@dep_tpl,@dep_step2,2,'财务中心负责人','','','[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0
WHERE @dep_step2 IS NOT NULL AND NOT EXISTS (SELECT 1 FROM settings.cfg_approval_node n WHERE n.step_id=@dep_step2 AND n.deleted=0);

-- ---------- biz_scene ----------
INSERT INTO `settings`.`cfg_biz_scene`
  (`id`,`app_code`,`biz_type`,`biz_name`,`form_schema`,`field_schema`,`table_bindings`,`perm_hint`,`source`,`sort`,`deleted`,`created_at`,`updated_at`,`subject_field`,`biz_id_kind`)
SELECT 2128905900000000301,'asset','asset.check.approve','资产盘点审批',
 '[{"code":"checkId","name":"盘点单","dataType":"STRING"},{"code":"no","name":"盘点单号","dataType":"STRING"},{"code":"checkName","name":"盘点名称","dataType":"STRING"},{"code":"scope","name":"盘点范围","dataType":"STRING"},{"code":"checker","name":"盘点人","dataType":"STRING"},{"code":"dept","name":"归属部门","dataType":"ORG"},{"code":"applicant","name":"申请人","dataType":"STRING"}]',
 '[{"code":"no","name":"盘点单号","source":"FORM","format":"text"},{"code":"checkName","name":"盘点名称","source":"FORM","format":"text"},{"code":"scope","name":"盘点范围","source":"FORM","format":"text"},{"code":"checker","name":"盘点人","source":"FORM","format":"text"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"}]',
 '{"appCode":"asset","subjectKey":"checkId","tables":[{"table":"ast_check","label":"资产盘点单","main":true,"mode":"MAIN_ROW"}]}','','REGISTER',27,0,NOW(),NOW(),'checkId','DOC'
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_biz_scene s WHERE s.biz_type='asset.check.approve' AND s.deleted=0);
INSERT INTO `settings`.`cfg_biz_scene`
  (`id`,`app_code`,`biz_type`,`biz_name`,`form_schema`,`field_schema`,`table_bindings`,`perm_hint`,`source`,`sort`,`deleted`,`created_at`,`updated_at`,`subject_field`,`biz_id_kind`)
SELECT 2128905900000000302,'asset','asset.depreciation.approve','资产折旧审批',
 '[{"code":"depreciationId","name":"折旧明细","dataType":"STRING"},{"code":"no","name":"折旧单号","dataType":"STRING"},{"code":"cardNo","name":"资产编号","dataType":"STRING"},{"code":"assetName","name":"资产名称","dataType":"STRING"},{"code":"period","name":"会计期间","dataType":"STRING"},{"code":"amount","name":"本期折旧额","dataType":"NUMBER"},{"code":"subject","name":"折旧科目","dataType":"STRING"},{"code":"dept","name":"归属部门","dataType":"ORG"},{"code":"applicant","name":"申请人","dataType":"STRING"}]',
 '[{"code":"cardNo","name":"资产编号","source":"FORM","format":"text"},{"code":"assetName","name":"资产名称","source":"FORM","format":"text"},{"code":"period","name":"会计期间","source":"FORM","format":"text"},{"code":"amount","name":"本期折旧额","source":"FORM","format":"money"},{"code":"subject","name":"折旧科目","source":"FORM","format":"text"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"}]',
 '{"appCode":"asset","subjectKey":"depreciationId","tables":[{"table":"ast_depreciation","label":"资产折旧明细","main":true,"mode":"MAIN_ROW"}]}','','REGISTER',28,0,NOW(),NOW(),'depreciationId','DOC'
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_biz_scene s WHERE s.biz_type='asset.depreciation.approve' AND s.deleted=0);

SELECT '228 approval fix done' AS result;
