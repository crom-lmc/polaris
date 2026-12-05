-- 190 资产中心审批模板补齐（2026-12-05）
-- 背景：141 脚本用 9024/9025、9141~9146、9251~9256 建资产审批配置，但这些 ID 已被
-- 合同/服务域占用，INSERT IGNORE 全部跳过，导致 asset.use.approve / asset.dispose.approve
-- 没有可用模板，审批开关打开后也无法发起审批。
-- 处理：改用不冲突的雪花 ID 段重建，按 biz_type 幂等（已存在则跳过），不改动任何存量模板。

INSERT INTO `settings`.`cfg_approval_template`
  (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`)
SELECT 2128905900000000001, 'asset_use_default', '资产领用审批流程', 'asset', 'asset.use.approve', '资产领用', 1, 1, '部门负责人审批（E2E 补齐）', 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (
  SELECT 1 FROM `settings`.`cfg_approval_template` WHERE `biz_type` = 'asset.use.approve' AND `deleted` = 0);

INSERT INTO `settings`.`cfg_approval_template`
  (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`)
SELECT 2128905900000000002, 'asset_dispose_default', '资产报废审批流程', 'asset', 'asset.dispose.approve', '资产报废', 1, 1, '部门负责人 → 财务中心负责人（E2E 补齐）', 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (
  SELECT 1 FROM `settings`.`cfg_approval_template` WHERE `biz_type` = 'asset.dispose.approve' AND `deleted` = 0);

-- 领用：1 步（部门负责人）
INSERT INTO `settings`.`cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`, `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
SELECT 2128905900000000011, 2128905900000000001, 1, '部门审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_step` WHERE `id` = 2128905900000000011);

INSERT INTO `settings`.`cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`, `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`, `created_at`, `updated_at`, `is_fallback`, `child_chain`)
SELECT 2128905900000000021, 2128905900000000001, 2128905900000000011, 1, '部门负责人', '', '',
       '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]', 'ANY', 0, 1, 'SKIP', NULL, 0, NOW(), NOW(), 0, 0
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_node` WHERE `id` = 2128905900000000021);

-- 报废：2 步（部门负责人 → 财务中心负责人）
INSERT INTO `settings`.`cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`, `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
SELECT 2128905900000000012, 2128905900000000002, 1, '部门审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_step` WHERE `id` = 2128905900000000012);

INSERT INTO `settings`.`cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`, `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
SELECT 2128905900000000013, 2128905900000000002, 2, '财务中心审批', '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_step` WHERE `id` = 2128905900000000013);

INSERT INTO `settings`.`cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`, `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`, `created_at`, `updated_at`, `is_fallback`, `child_chain`)
SELECT 2128905900000000022, 2128905900000000002, 2128905900000000012, 1, '部门负责人', '', '',
       '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]', 'ANY', 0, 1, 'SKIP', NULL, 0, NOW(), NOW(), 0, 0
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_node` WHERE `id` = 2128905900000000022);

INSERT INTO `settings`.`cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`, `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`, `created_at`, `updated_at`, `is_fallback`, `child_chain`)
SELECT 2128905900000000023, 2128905900000000002, 2128905900000000013, 2, '财务中心负责人', '', '',
       '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]', 'ANY', 0, 1, 'SKIP', NULL, 0, NOW(), NOW(), 0, 0
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `settings`.`cfg_approval_node` WHERE `id` = 2128905900000000023);
