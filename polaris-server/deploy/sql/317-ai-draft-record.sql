-- ============================================================
-- 317 AI 生成单据草稿留存记录
-- 用途：AI 生成表单草稿时独立落库，管理端可按账号/单据/字段查询，
--       并标记是否已带入原表单；不写业务库、不自动提交。
-- 执行：mysql --default-character-set=utf8mb4 < 317-ai-draft-record.sql
-- ============================================================

CREATE TABLE IF NOT EXISTS `polaris_ai`.`ai_draft_record` (
  `id` bigint(20) NOT NULL COMMENT '雪花主键',
  `account_id` varchar(64) NOT NULL DEFAULT '' COMMENT '账号ID',
  `username` varchar(64) NOT NULL DEFAULT '' COMMENT '账号',
  `tpl_key` varchar(64) NOT NULL DEFAULT '' COMMENT '单据模板key',
  `label` varchar(128) NOT NULL DEFAULT '' COMMENT '单据名称',
  `form_title` varchar(128) NOT NULL DEFAULT '' COMMENT '原表单标题',
  `form_system` varchar(128) NOT NULL DEFAULT '' COMMENT '所属业务系统',
  `form_route` varchar(512) NOT NULL DEFAULT '' COMMENT '原表单路由',
  `question` varchar(500) NOT NULL DEFAULT '' COMMENT '脱敏后的原始提问',
  `fields_json` text COMMENT '草稿字段JSON（已脱敏）',
  `model_key` varchar(64) NOT NULL DEFAULT '' COMMENT '生成模型key',
  `state` varchar(32) NOT NULL DEFAULT '已生成' COMMENT '已生成 / 已带入原表单',
  `goto_at` datetime DEFAULT NULL COMMENT '带入原表单时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` tinyint(4) NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_account_time` (`account_id`, `created_at`),
  KEY `idx_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 生成单据草稿留存记录';

-- 新增「表单记录」查看权限，与「使用记录」同口径授权
INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES
  (2026122300000003106,'ai:draft:view','表单记录',1,0,5,'AI 生成单据草稿留存记录查看',NOW(),NOW(),0,'ai');

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='ai' AND p.`deleted`=0
WHERE r.`code` IN ('SUPER_ADMIN','AI_ADMIN') AND r.`deleted`=0;

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='ai' AND p.`deleted`=0 AND p.`code`='ai:draft:view'
WHERE r.`code`='AI_USER' AND r.`deleted`=0;
