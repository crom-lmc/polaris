-- 供应商黑名单：移入/移出均走审批中心 + 合同概览菜单权限
-- 幂等：建表 IF NOT EXISTS；模板/步骤/节点/场景/页面/单号/权限均只在缺失时补。
-- 执行环境：settings sql.init.mode=never，本脚本需分别在 contract 库与 settings/sso_ms 库手工执行。
-- 中文执行：mysql --default-character-set=utf8mb4 < 106-contract-partner-blacklist.sql
-- 备份：执行前先备份 settings.cfg_approval_*、cfg_biz_scene、cfg_code_rule 与 sso_permission 相关表。

-- 1. 业务表（contract 库）
CREATE TABLE IF NOT EXISTS `contract_partner_blacklist` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `no` varchar(32) NOT NULL COMMENT 'HMD-yyyy-XXXXXX（settings 单号规则）',
  `partner_code` varchar(64) NOT NULL COMMENT '供应商编码（contract_partner.code）',
  `partner_name` varchar(200) NOT NULL DEFAULT '' COMMENT '供应商名称快照',
  `reason` varchar(500) NOT NULL DEFAULT '' COMMENT '拉黑原因',
  `permanent` tinyint(1) NOT NULL DEFAULT 0 COMMENT '1=永久拉黑，0=按起止日期',
  `start_date` date DEFAULT NULL COMMENT '拉黑起始日期；永久可空',
  `end_date` date DEFAULT NULL COMMENT '拉黑结束日期；永久可空',
  `status` varchar(24) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING/ACTIVE/REJECTED/RELEASING/RELEASED',
  `dept` varchar(100) NOT NULL DEFAULT '' COMMENT '归属部门',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（数据权限，取供应商 orgCode）',
  `applicant_id` bigint(20) DEFAULT NULL COMMENT '申请人账号ID',
  `applicant_name` varchar(64) NOT NULL DEFAULT '' COMMENT '申请人名称',
  `file_ids` varchar(1000) NOT NULL DEFAULT '' COMMENT '附件 file_id，逗号分隔',
  `release_reason` varchar(500) NOT NULL DEFAULT '' COMMENT '移出原因',
  `release_applicant_id` bigint(20) DEFAULT NULL COMMENT '移出申请人账号ID',
  `release_applicant_name` varchar(64) NOT NULL DEFAULT '' COMMENT '移出申请人名称',
  `released_at` datetime DEFAULT NULL COMMENT '审批通过移出时间',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_blacklist_no` (`no`,`deleted`),
  KEY `idx_blacklist_partner` (`partner_code`,`status`,`deleted`),
  KEY `idx_blacklist_org` (`org_code`,`status`,`deleted`),
  KEY `idx_blacklist_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='供应商黑名单（移入/移出均走审批中心）';

-- 2. 配置备份
CREATE TABLE IF NOT EXISTS settings.bak_106_cfg_approval_template AS SELECT * FROM settings.cfg_approval_template;
CREATE TABLE IF NOT EXISTS settings.bak_106_cfg_approval_step AS SELECT * FROM settings.cfg_approval_step;
CREATE TABLE IF NOT EXISTS settings.bak_106_cfg_approval_node AS SELECT * FROM settings.cfg_approval_node;
CREATE TABLE IF NOT EXISTS settings.bak_106_cfg_approval_page AS SELECT * FROM settings.cfg_approval_page;
CREATE TABLE IF NOT EXISTS settings.bak_106_cfg_biz_scene AS SELECT * FROM settings.cfg_biz_scene;
CREATE TABLE IF NOT EXISTS settings.bak_106_cfg_code_rule AS SELECT * FROM settings.cfg_code_rule;
CREATE TABLE IF NOT EXISTS sso_ms.bak_106_sso_permission AS SELECT * FROM sso_ms.sso_permission;
CREATE TABLE IF NOT EXISTS sso_ms.bak_106_sso_role_permission AS SELECT * FROM sso_ms.sso_role_permission;

START TRANSACTION;

-- 3. 单号规则：HMD-yyyy-XXXXXX（11416=GYS 往来单位，11417=FK，11418=QS，11419=SK，本条用 11420）
INSERT IGNORE INTO `settings`.`cfg_code_rule`
    (`id`,`app_code`,`table_name`,`prefix`,`separator_char`,`seq_length`,`pad_zero`,
     `reset_monthly`,`start_no`,`date_format`,`expr_format`,`last_no`,`last_period`,`deleted`,`created_at`,`updated_at`)
VALUES
    (11420, 'contract', 'contract_partner_blacklist', 'HMD', '-', 6, 1, 0, 1, 'yyyy',
     '{prefix}-{date}-{seq}', 0, '', 0, NOW(), NOW());

-- 4. 审批模板：移入 9031 / 移出 9032，均为部门负责人 → 财务中心负责人
INSERT INTO settings.cfg_approval_template
    (id, code, name, app_code, biz_type, biz_name, enabled, version, remark, deleted, created_at, updated_at)
SELECT 9031, 'contract_partner_blacklist_default', '供应商黑名单移入审批流程', 'contract',
       'contract.partner.blacklist', '供应商黑名单移入', 1, 1, '部门负责人 → 财务中心负责人', 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_template t WHERE t.code = 'contract_partner_blacklist_default');
INSERT INTO settings.cfg_approval_template
    (id, code, name, app_code, biz_type, biz_name, enabled, version, remark, deleted, created_at, updated_at)
SELECT 9032, 'contract_partner_blacklist_release_default', '供应商黑名单移出审批流程', 'contract',
       'contract.partner.blacklist.release', '供应商黑名单移出', 1, 1, '部门负责人 → 财务中心负责人', 0, NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_template t WHERE t.code = 'contract_partner_blacklist_release_default');

INSERT INTO settings.cfg_approval_step
    (id, template_id, seq, name, condition_expr, condition_desc, reject_action, deleted, created_at, updated_at,
     parent_node_id, branch_path, depth, ui_kind, sla_hours)
SELECT v.id, v.template_id, v.seq, v.name, '', '', 'END', 0, NOW(), NOW(), NULL, '', 0, 'APPROVER', 24
FROM (
    SELECT 9211 AS id, 9031 AS template_id, 1 AS seq, '部门审批' AS name
    UNION ALL SELECT 9212, 9031, 2, '财务中心审批'
    UNION ALL SELECT 9213, 9032, 1, '部门审批'
    UNION ALL SELECT 9214, 9032, 2, '财务中心审批'
) v
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_step s WHERE s.id = v.id);

INSERT INTO settings.cfg_approval_node
    (id, template_id, step_id, seq, name, condition_expr, condition_desc, approvers, approve_mode,
     allow_self, skip_same, on_empty, timeout_hours, deleted, created_at, updated_at, is_fallback, child_chain)
SELECT v.id, v.template_id, v.step_id, v.seq, v.name, '', '', v.approvers, 'ANY', 0, 1, 'BLOCK',
       NULL, 0, NOW(), NOW(), 0, 0
FROM (
    SELECT 9311 AS id, 9031 AS template_id, 9211 AS step_id, 1 AS seq, '部门负责人' AS name,
           '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]' AS approvers
    UNION ALL SELECT 9312, 9031, 9212, 2, '财务中心负责人',
           '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]'
    UNION ALL SELECT 9313, 9032, 9213, 1, '部门负责人',
           '[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]'
    UNION ALL SELECT 9314, 9032, 9214, 2, '财务中心负责人',
           '[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]'
) v
WHERE NOT EXISTS (SELECT 1 FROM settings.cfg_approval_node n WHERE n.id = v.id);

-- 5. 业务场景：主体是黑名单单据本身（DOC / MAIN_ROW），字段键与 buildApprovalStart.formData 对齐
SET @scene_base = (SELECT MAX(id) FROM settings.cfg_biz_scene);
INSERT INTO settings.cfg_biz_scene
    (id, app_code, biz_type, biz_name, form_schema, field_schema, table_bindings,
     perm_hint, source, sort, deleted, subject_field, biz_id_kind)
SELECT @scene_base + v.n, 'contract', v.biz_type, v.biz_name, v.form_schema, v.field_schema, v.table_bindings,
       '', 'REGISTER', v.sort, 0, 'blacklistId', 'DOC'
FROM (
    SELECT 1 AS n, 'contract.partner.blacklist' AS biz_type, '供应商黑名单移入审批' AS biz_name, 62 AS sort,
           '[{"code":"blacklistId","name":"黑名单单","dataType":"STRING","remark":""},{"code":"no","name":"单号","dataType":"STRING","remark":""},{"code":"partnerCode","name":"供应商编码","dataType":"STRING","remark":""},{"code":"partnerName","name":"供应商名称","dataType":"STRING","remark":""},{"code":"reason","name":"拉黑原因","dataType":"STRING","remark":""},{"code":"permanent","name":"拉黑方式","dataType":"STRING","remark":""},{"code":"startDate","name":"起始日期","dataType":"DATE","remark":""},{"code":"endDate","name":"结束日期","dataType":"DATE","remark":""},{"code":"dept","name":"归属部门","dataType":"ORG","remark":""},{"code":"applicant","name":"申请人","dataType":"STRING","remark":""},{"code":"fileIds","name":"附件","dataType":"ATTACHMENT","remark":""},{"code":"activeContractCount","name":"执行中合同数","dataType":"NUMBER","remark":""}]' AS form_schema,
           '[{"code":"no","name":"单号","source":"FORM","format":"text"},{"code":"partnerCode","name":"供应商编码","source":"FORM","format":"text"},{"code":"partnerName","name":"供应商名称","source":"FORM","format":"text"},{"code":"reason","name":"拉黑原因","source":"FORM","format":"text"},{"code":"permanent","name":"拉黑方式","source":"FORM","format":"text"},{"code":"startDate","name":"起始日期","source":"FORM","format":"date"},{"code":"endDate","name":"结束日期","source":"FORM","format":"date"},{"code":"fileIds","name":"附件","source":"FORM","format":"attachment"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"},{"code":"activeContractCount","name":"执行中合同数","source":"FORM","format":"text"}]' AS field_schema,
           '{"appCode":"contract","subjectKey":"blacklistId","subjectField":"blacklistId","bizIdKind":"DOC","tables":[{"table":"contract_partner_blacklist","label":"供应商黑名单","main":true,"mode":"MAIN_ROW"}]}' AS table_bindings
    UNION ALL
    SELECT 2, 'contract.partner.blacklist.release', '供应商黑名单移出审批', 63,
           '[{"code":"blacklistId","name":"黑名单单","dataType":"STRING","remark":""},{"code":"no","name":"单号","dataType":"STRING","remark":""},{"code":"partnerCode","name":"供应商编码","dataType":"STRING","remark":""},{"code":"partnerName","name":"供应商名称","dataType":"STRING","remark":""},{"code":"reason","name":"原拉黑原因","dataType":"STRING","remark":""},{"code":"permanent","name":"拉黑方式","dataType":"STRING","remark":""},{"code":"startDate","name":"起始日期","dataType":"DATE","remark":""},{"code":"endDate","name":"结束日期","dataType":"DATE","remark":""},{"code":"dept","name":"归属部门","dataType":"ORG","remark":""},{"code":"applicant","name":"申请人","dataType":"STRING","remark":""},{"code":"fileIds","name":"附件","dataType":"ATTACHMENT","remark":""},{"code":"activeContractCount","name":"执行中合同数","dataType":"NUMBER","remark":""},{"code":"releaseReason","name":"移出原因","dataType":"STRING","remark":""}]',
           '[{"code":"no","name":"单号","source":"FORM","format":"text"},{"code":"partnerCode","name":"供应商编码","source":"FORM","format":"text"},{"code":"partnerName","name":"供应商名称","source":"FORM","format":"text"},{"code":"reason","name":"原拉黑原因","source":"FORM","format":"text"},{"code":"permanent","name":"拉黑方式","source":"FORM","format":"text"},{"code":"startDate","name":"起始日期","source":"FORM","format":"date"},{"code":"endDate","name":"结束日期","source":"FORM","format":"date"},{"code":"fileIds","name":"附件","source":"FORM","format":"attachment"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"},{"code":"activeContractCount","name":"执行中合同数","source":"FORM","format":"text"},{"code":"releaseReason","name":"移出原因","source":"FORM","format":"text"}]',
           '{"appCode":"contract","subjectKey":"blacklistId","subjectField":"blacklistId","bizIdKind":"DOC","tables":[{"table":"contract_partner_blacklist","label":"供应商黑名单","main":true,"mode":"MAIN_ROW"}]}'
) v
WHERE NOT EXISTS (
    SELECT 1 FROM settings.cfg_biz_scene s WHERE s.biz_type = v.biz_type
);

-- 6. 审批详情页面配置：业务页面为 1 列，sections.columns=1、所有字段 span=1
SET @page_base = (SELECT MAX(id) FROM settings.cfg_approval_page);
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base + t.id - 9000, t.id, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"blacklist","title":"供应商黑名单信息","columns":1,"emphasis":true,"fields":[{"key":"no","label":"单号","source":"FORM","format":"text","span":1},{"key":"partnerCode","label":"供应商编码","source":"FORM","format":"text","span":1},{"key":"partnerName","label":"供应商名称","source":"FORM","format":"text","span":1},{"key":"reason","label":"拉黑原因","source":"FORM","format":"text","span":1},{"key":"permanent","label":"拉黑方式","source":"FORM","format":"text","span":1},{"key":"startDate","label":"起始日期","source":"FORM","format":"date","span":1},{"key":"endDate","label":"结束日期","source":"FORM","format":"date","span":1},{"key":"fileIds","label":"附件","source":"FORM","format":"attachment","span":1},{"key":"dept","label":"归属部门","source":"FORM","format":"text","span":1},{"key":"applicant","label":"申请人","source":"FORM","format":"text","span":1},{"key":"activeContractCount","label":"执行中合同数（只读提示）","source":"FORM","format":"text","span":1},{"key":"releaseReason","label":"移出原因","source":"FORM","format":"text","span":1},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text","span":1}]}],"actions":["APPROVE","REJECT"]}',
       '', 1, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
WHERE t.code IN ('contract_partner_blacklist_default', 'contract_partner_blacklist_release_default') AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = t.id AND p.view = 'APPROVAL' AND p.deleted = 0
  );

-- 7. 菜单与按钮权限：合同概览 + 供应商黑名单
INSERT IGNORE INTO `sso_ms`.`sso_permission`
    (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES
    (2026113000000000901, 'contract:overview:view', '合同概览', 1, 0, 0, '', NOW(), NOW(), 0, 'contract'),
    (2026113000000000902, 'contract:blacklist:list', '供应商黑名单', 1, 0, 9, '', NOW(), NOW(), 0, 'contract');

INSERT IGNORE INTO `sso_ms`.`sso_permission`
    (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 2026113000000000903, 'contract:blacklist:edit', '维护黑名单', 2, m.id, 1, '', NOW(), NOW(), 0, 'contract'
FROM sso_ms.sso_permission m
WHERE m.code = 'contract:blacklist:list' AND m.app_code = 'contract' AND m.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission p WHERE p.code = 'contract:blacklist:edit' AND p.app_code = 'contract');
INSERT IGNORE INTO `sso_ms`.`sso_permission`
    (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 2026113000000000904, 'contract:blacklist:submit', '提交黑名单审批', 2, m.id, 2, '', NOW(), NOW(), 0, 'contract'
FROM sso_ms.sso_permission m
WHERE m.code = 'contract:blacklist:list' AND m.app_code = 'contract' AND m.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission p WHERE p.code = 'contract:blacklist:submit' AND p.app_code = 'contract');
INSERT IGNORE INTO `sso_ms`.`sso_permission`
    (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 2026113000000000905, 'contract:blacklist:release', '移出黑名单', 2, m.id, 3, '', NOW(), NOW(), 0, 'contract'
FROM sso_ms.sso_permission m
WHERE m.code = 'contract:blacklist:list' AND m.app_code = 'contract' AND m.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission p WHERE p.code = 'contract:blacklist:release' AND p.app_code = 'contract');

-- 8. 角色授权：管理员、合同用户、采购岗与超管（销售岗不需要维护供应商黑名单）
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_ms.sso_role r
JOIN sso_ms.sso_permission p
  ON p.app_code = 'contract' AND p.deleted = 0
 AND p.code IN ('contract:overview:view', 'contract:blacklist:list',
                'contract:blacklist:edit', 'contract:blacklist:submit', 'contract:blacklist:release')
WHERE r.deleted = 0
  AND r.code IN ('CONTRACT_ADMIN', 'CONTRACT_USER', 'CONTRACT_PURCHASE_STAFF', 'SUPER_ADMIN');

COMMIT;

-- 9. 执行后校验
SELECT 'template' AS entity, COUNT(*) AS cnt FROM settings.cfg_approval_template WHERE biz_type LIKE 'contract.partner.blacklist%' AND deleted = 0;
SELECT 'step' AS entity, COUNT(*) AS cnt FROM settings.cfg_approval_step WHERE template_id IN (9031,9032) AND deleted = 0;
SELECT 'node' AS entity, COUNT(*) AS cnt FROM settings.cfg_approval_node WHERE template_id IN (9031,9032) AND deleted = 0;
SELECT 'page' AS entity, COUNT(*) AS cnt FROM settings.cfg_approval_page p JOIN settings.cfg_approval_template t ON p.template_id = t.id WHERE t.biz_type LIKE 'contract.partner.blacklist%' AND p.view = 'APPROVAL' AND p.deleted = 0;
SELECT 'scene' AS entity, biz_type, subject_field, biz_id_kind FROM settings.cfg_biz_scene WHERE biz_type LIKE 'contract.partner.blacklist%' AND deleted = 0;
SELECT 'code_rule' AS entity, id, prefix, expr_format, last_no FROM settings.cfg_code_rule WHERE id = 11420;
SELECT 'permission' AS entity, code, type, parent_id, sort FROM sso_ms.sso_permission WHERE app_code = 'contract' AND (code LIKE 'contract:blacklist:%' OR code = 'contract:overview:view') ORDER BY sort;
SELECT 'role_grant' AS entity, r.code, COUNT(*) AS cnt FROM sso_ms.sso_role_permission rp JOIN sso_ms.sso_role r ON rp.role_id = r.id JOIN sso_ms.sso_permission p ON rp.permission_id = p.id WHERE p.code IN ('contract:overview:view', 'contract:blacklist:list') GROUP BY r.code;
