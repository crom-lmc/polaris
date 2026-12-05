-- =============================================================================
-- 141 - 服务台（北极星驿）与资产中心（北极星仓）初始化
-- 幂等：CREATE DATABASE/TABLE IF NOT EXISTS + INSERT IGNORE + 按 code 更新父级。
-- 生产执行：两个新服务 sql.init.mode=never，必须手工执行本脚本；
-- 中文 SQL 请用 --default-character-set=utf8mb4。
-- =============================================================================

CREATE DATABASE IF NOT EXISTS `polaris_service` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS `polaris_asset` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

-- ================================ 服务台库 ================================
USE `polaris_service`;

CREATE TABLE IF NOT EXISTS `svc_ticket` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `no` varchar(32) NOT NULL COMMENT 'SD-yyyyMMdd-XXXXXX（settings 单号规则）',
  `title` varchar(200) NOT NULL COMMENT '工单标题',
  `category` varchar(32) NOT NULL COMMENT 'IT/AD/HR 服务分类',
  `item_code` varchar(32) NOT NULL COMMENT '服务事项编码 IT-XX/AD-XX/HR-XX',
  `item_name` varchar(100) NOT NULL DEFAULT '' COMMENT '服务事项名称',
  `kind` varchar(32) NOT NULL DEFAULT 'service' COMMENT 'service/consumable/asset-use/asset-repair/purchase',
  `urgency` varchar(20) NOT NULL DEFAULT 'NORMAL' COMMENT 'LOW/NORMAL/HIGH',
  `description` varchar(2000) NOT NULL COMMENT '问题描述',
  `applicant_id` varchar(64) NOT NULL DEFAULT '' COMMENT '申请人账号ID（String）',
  `applicant_name` varchar(64) NOT NULL DEFAULT '' COMMENT '申请人',
  `dept_name` varchar(100) NOT NULL DEFAULT '' COMMENT '申请部门',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（数据权限）',
  `handler_name` varchar(64) NOT NULL DEFAULT '' COMMENT '处理人',
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/WAITING/PROCESSING/RESOLVED/CLOSED/REJECTED/CANCELLED',
  `source_no` varchar(64) NOT NULL DEFAULT '' COMMENT '跨域来源单号（资产维修/领用/低值易耗品/采购）',
  `expect_date` date DEFAULT NULL COMMENT '期望完成日期',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_svc_ticket_no` (`no`,`deleted`),
  KEY `idx_svc_ticket_org` (`org_code`,`deleted`),
  KEY `idx_svc_ticket_status` (`status`,`deleted`),
  KEY `idx_svc_ticket_applicant` (`applicant_id`,`deleted`),
  KEY `idx_svc_ticket_item` (`item_code`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务工单';

CREATE TABLE IF NOT EXISTS `svc_ticket_log` (
  `id` bigint(20) NOT NULL,
  `ticket_id` bigint(20) NOT NULL COMMENT 'svc_ticket.id',
  `action` varchar(32) NOT NULL COMMENT 'CREATE/SUBMIT/CLAIM/RESOLVE/CLOSE/...',
  `operator_name` varchar(64) NOT NULL DEFAULT '',
  `note` varchar(500) NOT NULL DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_svc_ticket_log_ticket` (`ticket_id`,`created_at`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工单流转日志';

CREATE TABLE IF NOT EXISTS `svc_assignment_rule` (
  `id` bigint(20) NOT NULL,
  `name` varchar(100) NOT NULL,
  `item_code` varchar(32) NOT NULL DEFAULT '' COMMENT '空表示全部分类',
  `priority` int(11) NOT NULL DEFAULT 0,
  `handler_name` varchar(64) NOT NULL DEFAULT '',
  `handler_org` varchar(100) NOT NULL DEFAULT '',
  `enabled` tinyint(1) NOT NULL DEFAULT 1,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_svc_rule_item` (`item_code`,`priority`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分派规则（二期）';

CREATE TABLE IF NOT EXISTS `svc_duty` (
  `id` bigint(20) NOT NULL,
  `duty_date` date NOT NULL,
  `handler_name` varchar(64) NOT NULL,
  `backup_name` varchar(64) NOT NULL DEFAULT '',
  `team_name` varchar(100) NOT NULL DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_svc_duty_date` (`duty_date`,`handler_name`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='值班排班（二期）';

CREATE TABLE IF NOT EXISTS `svc_satisfaction` (
  `id` bigint(20) NOT NULL,
  `ticket_id` bigint(20) NOT NULL,
  `score` int(11) NOT NULL COMMENT '1-5',
  `comment` varchar(1000) NOT NULL DEFAULT '',
  `rater_name` varchar(64) NOT NULL DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_svc_satisfaction_ticket` (`ticket_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='满意度评价（二期）';

CREATE TABLE IF NOT EXISTS `svc_todo` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL,
  `title` varchar(300) NOT NULL,
  `source` varchar(64) NOT NULL DEFAULT '' COMMENT 'service/asset/contract/finance',
  `source_no` varchar(64) NOT NULL DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'WAITING' COMMENT 'WAITING/DONE',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_svc_todo_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='统一待办（三期）';

CREATE TABLE IF NOT EXISTS `svc_faq` (
  `id` bigint(20) NOT NULL,
  `question` varchar(300) NOT NULL,
  `answer` varchar(4000) NOT NULL DEFAULT '',
  `item_code` varchar(32) NOT NULL DEFAULT '',
  `help_count` int(11) NOT NULL DEFAULT 0,
  `enabled` tinyint(1) NOT NULL DEFAULT 1,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_svc_faq_item` (`item_code`,`enabled`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='FAQ 知识（三期）';

-- ================================ 资产中心库 ================================
USE `polaris_asset`;

CREATE TABLE IF NOT EXISTS `ast_asset_card` (
  `id` bigint(20) NOT NULL,
  `asset_no` varchar(32) NOT NULL COMMENT 'ZC-yyyyMMdd-XXXXXX（settings 单号规则）',
  `name` varchar(200) NOT NULL,
  `category` varchar(64) NOT NULL DEFAULT '',
  `spec` varchar(200) NOT NULL DEFAULT '',
  `unit` varchar(20) NOT NULL DEFAULT '',
  `original_value` decimal(18,2) NOT NULL DEFAULT 0.00 COMMENT '原值',
  `dept_name` varchar(100) NOT NULL DEFAULT '',
  `custodian` varchar(64) NOT NULL DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'IDLE' COMMENT 'IDLE/IN_USE/REPAIR/DISPOSED',
  `source_no` varchar(64) NOT NULL DEFAULT '' COMMENT '来源入库单',
  `accept_no` varchar(64) NOT NULL DEFAULT '' COMMENT '来源验收单 JD-',
  `contract_no` varchar(64) NOT NULL DEFAULT '',
  `voucher_no` varchar(64) NOT NULL DEFAULT '' COMMENT '固定资产凭证',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_card_no` (`asset_no`,`deleted`),
  KEY `idx_ast_card_org` (`org_code`,`deleted`),
  KEY `idx_ast_card_status` (`status`,`deleted`),
  KEY `idx_ast_card_source` (`source_no`,`accept_no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='固定资产卡片（一物一卡）';

CREATE TABLE IF NOT EXISTS `ast_inbound` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL COMMENT 'RK-yyyyMMdd-XXXXXX',
  `accept_no` varchar(64) NOT NULL COMMENT '来源验收单 JD-',
  `contract_no` varchar(64) NOT NULL DEFAULT '',
  `item_name` varchar(200) NOT NULL,
  `spec` varchar(200) NOT NULL DEFAULT '',
  `unit` varchar(20) NOT NULL DEFAULT '',
  `qty` int(11) NOT NULL DEFAULT 1,
  `amount` decimal(18,2) NOT NULL DEFAULT 0.00,
  `supplier_name` varchar(200) NOT NULL DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'INBOUNDED',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_inbound_no` (`no`,`deleted`),
  KEY `idx_ast_inbound_accept` (`accept_no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产入库单';

CREATE TABLE IF NOT EXISTS `ast_use` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL COMMENT 'LY-yyyyMMdd-XXXXXX',
  `card_no` varchar(32) NOT NULL,
  `asset_name` varchar(200) NOT NULL DEFAULT '',
  `applicant_name` varchar(64) NOT NULL DEFAULT '',
  `dept_name` varchar(100) NOT NULL DEFAULT '',
  `use_date` varchar(20) NOT NULL DEFAULT '',
  `kind` varchar(16) NOT NULL DEFAULT '领用' COMMENT '领用/借用；借用必须填预计归还日期',
  `expect_return_date` varchar(20) NOT NULL DEFAULT '' COMMENT '预计归还日期',
  `purpose` varchar(500) NOT NULL DEFAULT '' COMMENT '用途',
  `remark` varchar(500) NOT NULL DEFAULT '' COMMENT '备注',
  `return_date` varchar(20) NOT NULL DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'IN_USE' COMMENT 'IN_USE/RETURNED',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_use_no` (`no`,`deleted`),
  KEY `idx_ast_use_card` (`card_no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产领用归还单';

CREATE TABLE IF NOT EXISTS `ast_consumable` (
  `id` bigint(20) NOT NULL,
  `name` varchar(200) NOT NULL,
  `category` varchar(64) NOT NULL DEFAULT '',
  `spec` varchar(200) NOT NULL DEFAULT '',
  `unit` varchar(20) NOT NULL DEFAULT '',
  `stock` int(11) NOT NULL DEFAULT 0,
  `threshold` int(11) NOT NULL DEFAULT 5,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_ast_consumable_org` (`org_code`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='低值易耗品库存';

CREATE TABLE IF NOT EXISTS `ast_consumable_out` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL COMMENT 'FY-yyyyMMdd-XXXXXX 费用单号',
  `item_id` bigint(20) NOT NULL,
  `item_name` varchar(200) NOT NULL DEFAULT '',
  `qty` int(11) NOT NULL,
  `applicant_name` varchar(64) NOT NULL DEFAULT '',
  `dept_name` varchar(100) NOT NULL DEFAULT '',
  `expense_no` varchar(64) NOT NULL DEFAULT '',
  `voucher_no` varchar(64) NOT NULL DEFAULT '' COMMENT '财务费用凭证，财务过账后回写',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_consumable_out_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='低值易耗品领用出库（走费用）';

CREATE TABLE IF NOT EXISTS `ast_transfer` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL,
  `card_no` varchar(32) NOT NULL,
  `from_dept` varchar(100) NOT NULL DEFAULT '',
  `to_dept` varchar(100) NOT NULL DEFAULT '',
  `custodian` varchar(64) NOT NULL DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'DONE',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_transfer_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产调拨（二期）';

CREATE TABLE IF NOT EXISTS `ast_repair` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL,
  `card_no` varchar(32) NOT NULL,
  `ticket_no` varchar(32) NOT NULL DEFAULT '' COMMENT '审批实例号（历史列名 ticket_no，兼容存量）',
  `fault` varchar(500) NOT NULL DEFAULT '',
  `vendor` varchar(200) NOT NULL DEFAULT '',
  `amount` decimal(18,2) NOT NULL DEFAULT 0.00,
  `status` varchar(20) NOT NULL DEFAULT 'WAITING',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_repair_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产维修（二期）';

CREATE TABLE IF NOT EXISTS `ast_check` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL,
  `check_name` varchar(100) NOT NULL DEFAULT '',
  `check_date` varchar(20) NOT NULL DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_check_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产盘点（二期）';

CREATE TABLE IF NOT EXISTS `ast_check_item` (
  `id` bigint(20) NOT NULL,
  `check_id` bigint(20) NOT NULL,
  `card_no` varchar(32) NOT NULL,
  `result` varchar(20) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/LOSS/DAMAGE',
  `dispose_no` varchar(32) NOT NULL DEFAULT '' COMMENT '盘亏后续处置单',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_ast_check_item_check` (`check_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产盘点明细（二期）';

CREATE TABLE IF NOT EXISTS `ast_depreciation` (
  `id` bigint(20) NOT NULL,
  `card_no` varchar(32) NOT NULL,
  `period` varchar(7) NOT NULL COMMENT 'yyyy-MM',
  `amount` decimal(18,2) NOT NULL DEFAULT 0.00,
  `voucher_no` varchar(64) NOT NULL DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_depreciation` (`card_no`,`period`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产折旧明细（二期）';

CREATE TABLE IF NOT EXISTS `ast_dispose` (
  `id` bigint(20) NOT NULL,
  `no` varchar(32) NOT NULL,
  `card_no` varchar(32) NOT NULL,
  `source_check_no` varchar(32) NOT NULL DEFAULT '' COMMENT '来源盘点单',
  `method` varchar(32) NOT NULL DEFAULT 'SCRAP' COMMENT 'SCRAP/TRANSFER/SALE',
  `amount` decimal(18,2) NOT NULL DEFAULT 0.00,
  `released_budget` decimal(18,2) NOT NULL DEFAULT 0.00,
  `voucher_no` varchar(64) NOT NULL DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_dispose_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产报废处置（二期）';

CREATE TABLE IF NOT EXISTS `ast_reconcile` (
  `id` bigint(20) NOT NULL,
  `period` varchar(7) NOT NULL,
  `ledger_gross` decimal(18,2) NOT NULL DEFAULT 0.00,
  `finance_gross` decimal(18,2) NOT NULL DEFAULT 0.00,
  `diff_amount` decimal(18,2) NOT NULL DEFAULT 0.00,
  `status` varchar(20) NOT NULL DEFAULT 'DONE',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ast_reconcile_period` (`period`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='账实核对（三期）';

-- ================================ SSO 应用 / 权限 / 角色 ================================
INSERT IGNORE INTO `sso_ms`.`sso_application`
  (`id`,`code`,`name`,`app_type`,`base_url`,`app_secret`,`icon`,`remark`,`status`,`sort`,`created_at`,`updated_at`,`deleted`,`redirect_uri`)
VALUES
  (2026120200000000504,'service','北极星驿·服务台','PORTAL','https://polaris-service.laimengchao.site','__SET_SSO_SERVICE_APP_SECRET__','/icons/service.svg','服务台：服务目录、工单、分派、SLA 与满意度',1,14,NOW(),NOW(),0,'https://polaris-service.laimengchao.site/callback'),
  (2026120200000000505,'asset','北极星仓·资产中心','MANAGEMENT','https://polaris-asset.laimengchao.site','__SET_SSO_ASSET_APP_SECRET__','/icons/asset.svg','资产中心：资产卡片、入库、领用、盘点、折旧、报废与账实核对',1,15,NOW(),NOW(),0,'https://polaris-asset.laimengchao.site/callback');

-- 已执行过 141 的库统一纠正分组与图标：服务台→星员生活区(PORTAL)，资产中心→指挥舰桥(MANAGEMENT)。
UPDATE `sso_ms`.`sso_application`
   SET `name`='北极星驿·服务台', `app_type`='PORTAL', `icon`='/icons/service.svg',
       `base_url`='https://polaris-service.laimengchao.site',
       `redirect_uri`='https://polaris-service.laimengchao.site/callback', `updated_at`=NOW()
 WHERE `code`='service' AND `deleted`=0;
UPDATE `sso_ms`.`sso_application`
   SET `name`='北极星仓·资产中心', `app_type`='MANAGEMENT', `icon`='/icons/asset.svg',
       `base_url`='https://polaris-asset.laimengchao.site',
       `redirect_uri`='https://polaris-asset.laimengchao.site/callback', `updated_at`=NOW()
 WHERE `code`='asset' AND `deleted`=0;

INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES
  (2026120200000003001,'service:dashboard:view','工作台',1,0,0,'',NOW(),NOW(),0,'service'),
  (2026120200000003002,'service:catalog:list','服务目录',1,0,1,'',NOW(),NOW(),0,'service'),
  (2026120200000003004,'service:ticket:list','我的工单',1,0,2,'',NOW(),NOW(),0,'service'),
  (2026120200000003006,'service:pool:list','工单池',1,0,3,'',NOW(),NOW(),0,'service'),
  (2026120200000003008,'service:stats:list','基础统计',1,0,4,'',NOW(),NOW(),0,'service'),
  (2026120200000003009,'service:rule:list','分派规则',1,0,5,'',NOW(),NOW(),0,'service'),
  (2026120200000003010,'service:schedule:list','值班配置',1,0,6,'',NOW(),NOW(),0,'service'),
  (2026120200000003011,'service:satisfaction:list','满意度评价',1,0,7,'',NOW(),NOW(),0,'service'),
  (2026120200000003012,'service:faq:list','FAQ 知识',1,0,8,'',NOW(),NOW(),0,'service'),
  (2026120200000003013,'service:todo:list','统一待办',1,0,9,'',NOW(),NOW(),0,'service'),
  (2026120200000003003,'service:submit:create','提交工单入口',2,2026120200000003004,1,'',NOW(),NOW(),0,'service'),
  (2026120200000003005,'service:detail:list','查看工单详情',2,2026120200000003004,2,'',NOW(),NOW(),0,'service'),
  (2026120200000003021,'service:ticket:create','新建工单',2,2026120200000003004,3,'',NOW(),NOW(),0,'service'),
  (2026120200000003022,'service:ticket:edit','编辑工单',2,2026120200000003004,4,'',NOW(),NOW(),0,'service'),
  (2026120200000003023,'service:ticket:submit','提交审批',2,2026120200000003004,5,'',NOW(),NOW(),0,'service'),
  (2026120200000003024,'service:ticket:delete','删除工单',2,2026120200000003004,6,'',NOW(),NOW(),0,'service'),
  (2026120200000003007,'service:handle:list','接单处理视图',2,2026120200000003006,1,'工单池列表中的处理详情视图，不作为独立菜单',NOW(),NOW(),0,'service'),
  (2026120200000003025,'service:ticket:claim','认领工单',2,2026120200000003006,2,'',NOW(),NOW(),0,'service'),
  (2026120200000003026,'service:ticket:resolve','处理完成',2,2026120200000003006,3,'',NOW(),NOW(),0,'service'),
  (2026120200000003027,'service:ticket:close','关闭工单',2,2026120200000003006,4,'',NOW(),NOW(),0,'service'),
  (2026120200000003028,'service:catalog:edit','维护服务目录',2,0,1,'',NOW(),NOW(),0,'service'),
  (2026120200000003029,'service:rule:edit','维护分派规则',2,0,1,'',NOW(),NOW(),0,'service'),
  (2026120200000003030,'service:schedule:edit','维护值班',2,0,1,'',NOW(),NOW(),0,'service'),
  (2026120200000003031,'service:faq:edit','维护 FAQ',2,0,1,'',NOW(),NOW(),0,'service'),
  (2026120200000003032,'service:stats:export','导出统计',2,0,1,'',NOW(),NOW(),0,'service'),

  (2026120200000003101,'asset:dashboard:view','资产概览',1,0,0,'',NOW(),NOW(),0,'asset'),
  (2026120200000003102,'asset:card:list','资产卡片',1,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003103,'asset:inbound:list','入库管理',1,0,2,'',NOW(),NOW(),0,'asset'),
  (2026120200000003104,'asset:use:list','领用归还',1,0,3,'',NOW(),NOW(),0,'asset'),
  (2026120200000003105,'asset:consumable:list','低值易耗品',1,0,4,'',NOW(),NOW(),0,'asset'),
  (2026120200000003106,'asset:transfer:list','调拨管理',1,0,5,'',NOW(),NOW(),0,'asset'),
  (2026120200000003107,'asset:repair:list','维修管理',1,0,6,'',NOW(),NOW(),0,'asset'),
  (2026120200000003108,'asset:check:list','盘点管理',1,0,7,'',NOW(),NOW(),0,'asset'),
  (2026120200000003109,'asset:depreciation:list','折旧管理',1,0,8,'',NOW(),NOW(),0,'asset'),
  (2026120200000003110,'asset:dispose:list','报废处置',1,0,9,'',NOW(),NOW(),0,'asset'),
  (2026120200000003111,'asset:reconcile:list','账实核对',1,0,10,'',NOW(),NOW(),0,'asset'),
  (2026120200000003121,'asset:card:edit','维护资产卡片',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003122,'asset:inbound:edit','维护入库单',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003123,'asset:use:edit','维护领用单',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003124,'asset:consumable:edit','维护低值易耗品',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003125,'asset:transfer:edit','维护调拨单',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003126,'asset:repair:edit','维护维修单',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003127,'asset:check:edit','维护盘点单',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003128,'asset:depreciation:edit','维护折旧单',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003129,'asset:dispose:edit','维护报废单',2,0,1,'',NOW(),NOW(),0,'asset'),
  (2026120200000003130,'asset:reconcile:export','导到账实核对',2,0,1,'',NOW(),NOW(),0,'asset');

-- 按钮挂到各自菜单下；已挂过的存量行不动
-- 工单列表 / 新建入口 / 详情入口 / 增删改按钮统一挂「我的工单」，不再单列三个一级菜单。
-- 工单池 / 接单处理是同一工单的列表与处理详情视图，处理入口与处理按钮统一挂「工单池」。
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='service:ticket:list' AND m.`app_code`='service' SET p.`parent_id`=m.`id` WHERE p.`app_code`='service' AND p.`code` IN ('service:submit:create','service:detail:list','service:ticket:create','service:ticket:edit','service:ticket:submit','service:ticket:delete') AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='service:pool:list' AND m.`app_code`='service' SET p.`parent_id`=m.`id` WHERE p.`app_code`='service' AND p.`code` IN ('service:handle:list','service:ticket:claim','service:ticket:resolve','service:ticket:close') AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='service:catalog:list' AND m.`app_code`='service' SET p.`parent_id`=m.`id` WHERE p.`app_code`='service' AND p.`code`='service:catalog:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='service:rule:list' AND m.`app_code`='service' SET p.`parent_id`=m.`id` WHERE p.`app_code`='service' AND p.`code`='service:rule:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='service:schedule:list' AND m.`app_code`='service' SET p.`parent_id`=m.`id` WHERE p.`app_code`='service' AND p.`code`='service:schedule:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='service:faq:list' AND m.`app_code`='service' SET p.`parent_id`=m.`id` WHERE p.`app_code`='service' AND p.`code`='service:faq:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='service:stats:list' AND m.`app_code`='service' SET p.`parent_id`=m.`id` WHERE p.`app_code`='service' AND p.`code`='service:stats:export' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);

UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:card:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:card:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:inbound:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:inbound:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:use:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:use:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:consumable:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:consumable:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:transfer:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:transfer:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:repair:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:repair:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:check:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:check:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:depreciation:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:depreciation:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:dispose:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:dispose:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='asset:reconcile:list' AND m.`app_code`='asset' SET p.`parent_id`=m.`id` WHERE p.`app_code`='asset' AND p.`code`='asset:reconcile:export' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);

INSERT IGNORE INTO `sso_ms`.`sso_role` (`id`,`code`,`app_code`,`name`,`remark`,`created_at`,`updated_at`,`deleted`) VALUES
  (2026120200000000613,'SERVICE_ADMIN','service','服务台管理员','服务台全量菜单与按钮（工单列表/处理视图聚合）',NOW(),NOW(),0),
  (2026120200000000614,'SERVICE_USER','service','服务台用户','我的工单（列表/新增/详情聚合）与基础统计',NOW(),NOW(),0),
  (2026120200000000615,'ASSET_ADMIN','asset','资产中心管理员','资产中心全量菜单与按钮',NOW(),NOW(),0),
  (2026120200000000616,'ASSET_USER','asset','资产中心用户','卡片、领用与低值易耗品只读/领用',NOW(),NOW(),0);

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='service' AND p.`deleted`=0 WHERE r.`code`='SERVICE_ADMIN' AND r.`deleted`=0;
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='service' AND p.`deleted`=0 WHERE r.`code`='SERVICE_USER' AND r.`deleted`=0 AND p.`code` IN ('service:dashboard:view','service:catalog:list','service:submit:create','service:ticket:list','service:detail:list','service:stats:list','service:ticket:create','service:ticket:edit','service:ticket:submit','service:ticket:delete');
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='asset' AND p.`deleted`=0 WHERE r.`code`='ASSET_ADMIN' AND r.`deleted`=0;
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='asset' AND p.`deleted`=0 WHERE r.`code`='ASSET_USER' AND r.`deleted`=0 AND p.`code` IN ('asset:dashboard:view','asset:card:list','asset:inbound:list','asset:use:list','asset:consumable:list','asset:use:edit','asset:consumable:edit');

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r JOIN `sso_ms`.`sso_permission` p ON p.`app_code` IN ('service','asset') AND p.`deleted`=0 WHERE r.`code`='SUPER_ADMIN' AND r.`deleted`=0;

INSERT IGNORE INTO `sso_ms`.`sso_account_app` (`account_id`,`app_id`)
SELECT a.`id`, ap.`id` FROM `sso_ms`.`sso_account` a JOIN `sso_ms`.`sso_application` ap ON ap.`code` IN ('service','asset') AND ap.`deleted`=0 WHERE a.`deleted`=0 AND (a.`username` IN ('yanshi','wanghaoran') OR a.`id` BETWEEN 2700000000000040001 AND 2700000000000040012);
INSERT IGNORE INTO `sso_ms`.`sso_account_role` (`account_id`,`role_id`)
SELECT a.`id`, r.`id` FROM `sso_ms`.`sso_account` a JOIN `sso_ms`.`sso_role` r ON r.`code` IN ('SERVICE_ADMIN','ASSET_ADMIN') AND r.`deleted`=0 WHERE a.`deleted`=0 AND a.`username` IN ('yanshi','wanghaoran');

-- ================================ settings 配置种子 ================================
-- 单号配置备注字段：142 Migration 已统一补列；这里再做一次幂等兜底，保证 141 单独执行也可写入 remark。
CREATE TABLE IF NOT EXISTS `settings`.`bak_141_cfg_code_rule` AS SELECT * FROM `settings`.`cfg_code_rule`;
SET @code_rule_remark_141_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'settings' AND TABLE_NAME = 'cfg_code_rule' AND COLUMN_NAME = 'remark'
);
SET @code_rule_ddl_141 = IF(
  @code_rule_remark_141_exists = 0,
  'ALTER TABLE `settings`.`cfg_code_rule` ADD COLUMN `remark` varchar(255) NOT NULL DEFAULT '''' COMMENT ''业务单据说明，单号配置新增/编辑必填'' AFTER `table_name`',
  'SELECT 1'
);
PREPARE code_rule_stmt_141 FROM @code_rule_ddl_141;
EXECUTE code_rule_stmt_141;
DEALLOCATE PREPARE code_rule_stmt_141;

INSERT IGNORE INTO `settings`.`cfg_code_rule` (`id`, `app_code`, `table_name`, `remark`, `prefix`, `separator_char`, `seq_length`, `pad_zero`, `reset_monthly`, `start_no`, `date_format`, `expr_format`, `last_no`, `last_period`, `deleted`, `created_at`, `updated_at`) VALUES
  (11801,'service','svc_ticket','服务台工单','SD','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11802,'asset','ast_asset_card','资产卡片','ZC','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11803,'asset','ast_inbound','资产入库单','RK','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11804,'asset','ast_use','资产领用单','LY','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11805,'asset','ast_consumable_out','低值易耗品出库单','FY','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11806,'asset','ast_transfer','资产调拨单','DB','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11807,'asset','ast_repair','资产维修单','WX','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11808,'asset','ast_check','资产盘点单','PD','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11809,'asset','ast_dispose','资产报废单','BF','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW()),
  (11814,'service','svc_todo','服务台待办','RW','-',6,1,0,1,'yyyyMMdd','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW());
-- 存量规则若重复执行本脚本，INSERT IGNORE 不会覆盖 remark；142 Migration 统一回填存量备注。
-- 说明：svc_assignment_rule/svc_duty/svc_satisfaction/svc_faq 与 ast_depreciation/ast_reconcile
-- 表无 no 列，不配单号规则；强类型 Entity 不含 no 字段，create 不取号。

INSERT IGNORE INTO `settings`.`cfg_embed_point` (`id`, `code`, `app_code`, `module`, `name`, `value`, `built_in`, `sort`, `deleted`, `created_at`, `updated_at`) VALUES
  (2026120200000000040,'service.approval.enabled','service','服务台','工单审批开关（默认关闭）','false',1,1,0,NOW(),NOW()),
  (2026120200000000041,'service.sla.hours','service','服务台','默认 SLA 小时数','24',1,2,0,NOW(),NOW()),
  (2026120200000000042,'service.ticket.approval-amount','service','服务台','采购类工单审批升级线','50000',1,3,0,NOW(),NOW()),
  (2026120200000000043,'asset.depreciation.months','asset','资产中心','默认折旧月数','60',1,1,0,NOW(),NOW()),
  (2026120200000000044,'asset.reconcile.tolerance','asset','资产中心','账实核对容差','0.01',1,2,0,NOW(),NOW()),
  (2026120200000000045,'asset.disposal.approval-amount','asset','资产中心','报废处置审批升级线','50000',1,3,0,NOW(),NOW()),
  (2026120200000000046,'asset.approval.enabled','asset','资产中心','资产审批开关（默认关闭）','false',1,4,0,NOW(),NOW());
-- 审批默认关闭：即使历史库已插入 true，也统一幂等回落为 false（开关在埋点控制）
UPDATE `settings`.`cfg_embed_point` SET `value`='false', `name`='工单审批开关（默认关闭）', `updated_at`=NOW() WHERE `code`='service.approval.enabled' AND `deleted`=0;
UPDATE `settings`.`cfg_embed_point` SET `value`='false', `updated_at`=NOW() WHERE `code`='asset.approval.enabled' AND `deleted`=0;

INSERT IGNORE INTO `settings`.`cfg_dict_type` (`id`, `code`, `name`, `app_code`, `remark`, `built_in`, `status`, `deleted`, `created_at`, `updated_at`) VALUES
  (11710,'service.category','服务分类','service','',1,1,0,NOW(),NOW()),
  (11711,'service.item','服务事项','service','value 为 IT-XX/AD-XX/HR-XX，remark 为 JSON',1,1,0,NOW(),NOW()),
  (11712,'service.urgency','紧急程度','service','',1,1,0,NOW(),NOW()),
  (11713,'asset.category','资产分类','asset','',1,1,0,NOW(),NOW()),
  (11714,'asset.status','资产状态','asset','',1,1,0,NOW(),NOW()),
  (11715,'asset.consumable.category','低值易耗品分类','asset','',1,1,0,NOW(),NOW());

INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES
  (1520001,'service.category','IT','IT 服务',1,1,'',1,0,NOW(),NOW()),
  (1520002,'service.category','AD','行政服务',2,1,'',1,0,NOW(),NOW()),
  (1520003,'service.category','HR','HR 服务',3,1,'',1,0,NOW(),NOW()),
  (1520011,'service.item','IT-01','账号开通',1,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520012,'service.item','IT-02','权限变更',2,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520013,'service.item','IT-03','设备报修',3,1,'{"category":"IT 服务","kind":"asset-repair"}',1,0,NOW(),NOW()),
  (1520014,'service.item','IT-04','网络故障',4,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520015,'service.item','IT-05','软件安装',5,1,'{"category":"IT 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520016,'service.item','AD-01','办公用品申领',1,1,'{"category":"行政服务","kind":"consumable"}',1,0,NOW(),NOW()),
  (1520017,'service.item','AD-02','资产领用',2,1,'{"category":"行政服务","kind":"asset-use"}',1,0,NOW(),NOW()),
  (1520018,'service.item','AD-03','会议室预约',3,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520019,'service.item','AD-04','车辆使用',4,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520020,'service.item','AD-05','办公环境维修',5,1,'{"category":"行政服务","kind":"asset-repair"}',1,0,NOW(),NOW()),
  (1520021,'service.item','AD-06','物品采购申请',6,1,'{"category":"行政服务","kind":"purchase"}',1,0,NOW(),NOW()),
  (1520022,'service.item','AD-07','快递收发',7,1,'{"category":"行政服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520023,'service.item','HR-01','入离职手续',1,1,'{"category":"HR 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520024,'service.item','HR-02','证明开具',2,1,'{"category":"HR 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520025,'service.item','HR-03','薪资社保咨询',3,1,'{"category":"HR 服务","kind":"service"}',1,0,NOW(),NOW()),
  (1520031,'service.urgency','LOW','低',1,1,'',1,0,NOW(),NOW()),
  (1520032,'service.urgency','NORMAL','普通',2,1,'',1,0,NOW(),NOW()),
  (1520033,'service.urgency','HIGH','紧急',3,1,'',1,0,NOW(),NOW()),
  (1520041,'asset.category','IT_EQUIPMENT','IT 设备',1,1,'',1,0,NOW(),NOW()),
  (1520042,'asset.category','OFFICE','办公设备',2,1,'',1,0,NOW(),NOW()),
  (1520043,'asset.category','FURNITURE','家具用具',3,1,'',1,0,NOW(),NOW()),
  (1520051,'asset.status','IDLE','闲置',1,1,'',1,0,NOW(),NOW()),
  (1520052,'asset.status','IN_USE','使用中',2,1,'',1,0,NOW(),NOW()),
  (1520053,'asset.status','REPAIR','维修中',3,1,'',1,0,NOW(),NOW()),
  (1520054,'asset.status','DISPOSED','已处置',4,1,'',1,0,NOW(),NOW()),
  (1520061,'asset.consumable.category','OFFICE_SUPPLY','办公用品',1,1,'',1,0,NOW(),NOW()),
  (1520062,'asset.consumable.category','IT_SUPPLY','IT 耗材',2,1,'',1,0,NOW(),NOW());

-- ============================================================
-- 审批中心配置：模板/步骤/节点/页面/业务场景
-- 审批默认关闭（埋点 service/asset.approval.enabled=false），模板先就位，
-- 开关打开即可用；bizType 以 service. / asset. 开头，settings 据此路由跨机回调。
-- ============================================================
INSERT IGNORE INTO `settings`.`cfg_approval_template` (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`) VALUES
  (9022,'service_ticket_default','服务工单审批流程','service','service.ticket.approve','服务工单',1,1,'部门负责人审批',0,NOW(),NOW()),
  (9023,'service_ticket_senior','服务工单审批流程（采购升级）','service','service.ticket.approve.senior','服务工单',1,1,'部门负责人 → 财务中心负责人',0,NOW(),NOW()),
  (9024,'asset_use_default','资产领用审批流程','asset','asset.use.approve','资产领用',1,1,'部门负责人审批',0,NOW(),NOW()),
  (9025,'asset_dispose_default','资产报废审批流程','asset','asset.dispose.approve','资产报废',1,1,'部门负责人 → 财务中心负责人',0,NOW(),NOW());

INSERT IGNORE INTO `settings`.`cfg_approval_step` (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`, `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`) VALUES
  (9141,9022,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9142,9023,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9143,9023,2,'财务中心审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9144,9024,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9145,9025,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9146,9025,2,'财务中心审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24);

INSERT IGNORE INTO `settings`.`cfg_approval_node` (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`, `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`, `created_at`, `updated_at`, `is_fallback`, `child_chain`) VALUES
  (9251,9022,9141,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9252,9023,9142,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9253,9023,9143,2,'财务中心负责人','','','[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9254,9024,9144,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9255,9025,9145,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9256,9025,9146,2,'财务中心负责人','','','[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0);

INSERT IGNORE INTO `settings`.`cfg_biz_scene` (`id`, `app_code`, `biz_type`, `biz_name`, `form_schema`, `field_schema`, `table_bindings`, `perm_hint`, `source`, `sort`, `deleted`, `created_at`, `updated_at`, `subject_field`, `biz_id_kind`) VALUES
  (9322,'service','service.ticket.approve','服务工单审批','[{"code":"ticketId","name":"工单","dataType":"STRING"},{"code":"no","name":"工单号","dataType":"STRING"},{"code":"title","name":"标题","dataType":"STRING"},{"code":"itemCode","name":"服务事项","dataType":"STRING"},{"code":"kind","name":"事项类型","dataType":"STRING"},{"code":"urgency","name":"紧急程度","dataType":"STRING"},{"code":"dept","name":"归属部门","dataType":"ORG"},{"code":"applicant","name":"申请人","dataType":"STRING"}]','[{"code":"no","name":"工单号","source":"FORM","format":"text"},{"code":"title","name":"工单标题","source":"FORM","format":"text"},{"code":"itemCode","name":"服务事项","source":"FORM","format":"text"},{"code":"urgency","name":"紧急程度","source":"FORM","format":"text"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]','{"appCode":"service","subjectKey":"ticketId","tables":[{"table":"svc_ticket","label":"服务工单","main":true,"mode":"MAIN_ROW"}]}','','REGISTER',22,0,NOW(),NOW(),'ticketId','DOC'),
  (9323,'service','service.ticket.approve.senior','服务工单审批（采购升级）','[{"code":"ticketId","name":"工单","dataType":"STRING"},{"code":"no","name":"工单号","dataType":"STRING"},{"code":"title","name":"标题","dataType":"STRING"},{"code":"itemCode","name":"服务事项","dataType":"STRING"},{"code":"kind","name":"事项类型","dataType":"STRING"},{"code":"urgency","name":"紧急程度","dataType":"STRING"},{"code":"dept","name":"归属部门","dataType":"ORG"},{"code":"applicant","name":"申请人","dataType":"STRING"}]','[{"code":"no","name":"工单号","source":"FORM","format":"text"},{"code":"title","name":"工单标题","source":"FORM","format":"text"},{"code":"itemCode","name":"服务事项","source":"FORM","format":"text"},{"code":"urgency","name":"紧急程度","source":"FORM","format":"text"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]','{"appCode":"service","subjectKey":"ticketId","tables":[{"table":"svc_ticket","label":"服务工单","main":true,"mode":"MAIN_ROW"}]}','','REGISTER',23,0,NOW(),NOW(),'ticketId','DOC'),
  (9324,'asset','asset.use.approve','资产领用审批','[{"code":"useId","name":"领用单","dataType":"STRING"},{"code":"no","name":"领用单号","dataType":"STRING"},{"code":"assetNo","name":"资产编号","dataType":"STRING"},{"code":"assetName","name":"资产名称","dataType":"STRING"},{"code":"applicant","name":"申请人","dataType":"STRING"},{"code":"dept","name":"归属部门","dataType":"ORG"}]','[{"code":"no","name":"领用单号","source":"FORM","format":"text"},{"code":"assetName","name":"资产名称","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]','{"appCode":"asset","subjectKey":"useId","tables":[{"table":"ast_use","label":"资产领用单","main":true,"mode":"MAIN_ROW"}]}','','REGISTER',24,0,NOW(),NOW(),'useId','DOC'),
  (9325,'asset','asset.dispose.approve','资产报废审批','[{"code":"disposeId","name":"报废单","dataType":"STRING"},{"code":"no","name":"报废单号","dataType":"STRING"},{"code":"assetNo","name":"资产编号","dataType":"STRING"},{"code":"assetName","name":"资产名称","dataType":"STRING"},{"code":"reason","name":"报废原因","dataType":"STRING"},{"code":"dept","name":"归属部门","dataType":"ORG"},{"code":"applicant","name":"申请人","dataType":"STRING"}]','[{"code":"no","name":"报废单号","source":"FORM","format":"text"},{"code":"assetName","name":"资产名称","source":"FORM","format":"text"},{"code":"reason","name":"报废原因","source":"FORM","format":"text"},{"code":"dept","name":"归属部门","source":"FORM","format":"text"},{"code":"applicant","name":"申请人","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]','{"appCode":"asset","subjectKey":"disposeId","tables":[{"table":"ast_dispose","label":"资产报废单","main":true,"mode":"MAIN_ROW"}]}','','REGISTER',25,0,NOW(),NOW(),'disposeId','DOC');

SET @page_base_141 = (SELECT MAX(id) FROM settings.cfg_approval_page);
INSERT INTO settings.cfg_approval_page
    (id, template_id, view, render_mode, config, route_path, version, deleted, created_at, updated_at)
SELECT @page_base_141 + t.id - 9000, t.id, 'APPROVAL', 'SECTIONS',
       '{"renderMode":"SECTIONS","width":"M","titleTpl":"","tipExpr":"","sections":[{"key":"biz","title":"业务信息","columns":1,"emphasis":true,"fields":[{"key":"no","label":"单号","source":"FORM","format":"text","span":1},{"key":"title","label":"标题","source":"FORM","format":"text","span":1},{"key":"itemCode","label":"服务事项/资产","source":"FORM","format":"text","span":1},{"key":"dept","label":"归属部门","source":"FORM","format":"text","span":1},{"key":"applicant","label":"申请人","source":"FORM","format":"text","span":1},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text","span":1}]}],"actions":["APPROVE","REJECT"]}',
       '', 1, 0, NOW(), NOW()
FROM settings.cfg_approval_template t
WHERE t.code IN ('service_ticket_default','service_ticket_senior','asset_use_default','asset_dispose_default') AND t.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM settings.cfg_approval_page p
      WHERE p.template_id = t.id AND p.view = 'APPROVAL' AND p.deleted = 0
  );

-- ============================================================
-- 消息中心规则：服务台与资产中心关键动作站内消息/待办
-- ============================================================
INSERT IGNORE INTO `settings`.`cfg_notice_rule` (`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`) VALUES
  (11421,'service.ticket.created','service','服务台','工单创建提醒','工单已提交：{title}','你提交的工单「{title}」（{no}）已创建。详情：{link}',2,0,1,1,1,'','',0,NOW(),NOW()),
  (11422,'service.ticket.assigned','service','服务台','工单待处理提醒','待处理工单：{title}','有新的待处理工单「{title}」（{no}），请及时处理。详情：{link}',2,0,1,1,2,'','',0,NOW(),NOW()),
  (11423,'service.ticket.resolved','service','服务台','工单处理完成通知','工单已处理：{title}','你提交的工单「{title}」（{no}）已处理完成。详情：{link}',2,0,1,1,3,'','',0,NOW(),NOW()),
  (11424,'service.ticket.approved','service','服务台','工单审批通过通知','工单审批通过：{title}','你提交的工单「{title}」（{no}）审批已通过，进入待接单。详情：{link}',2,0,1,1,4,'','',0,NOW(),NOW()),
  (11425,'service.ticket.rejected','service','服务台','工单审批驳回通知','工单审批未通过：{title}','你提交的工单「{title}」（{no}）审批未通过，请修改后重新提交。详情：{link}',2,0,1,1,5,'','',0,NOW(),NOW()),
  (11431,'asset.use.created','asset','资产中心','资产领用申请提醒','资产领用申请：{title}','资产领用申请「{title}」（{no}）已提交。详情：{link}',2,0,1,1,1,'','',0,NOW(),NOW()),
  (11432,'asset.use.returned','asset','资产中心','资产归还提醒','资产已归还：{title}','资产「{title}」（{no}）已归还，请确认。详情：{link}',2,0,1,1,2,'','',0,NOW(),NOW()),
  (11433,'asset.inbound.created','asset','资产中心','资产入库提醒','资产入库：{title}','资产入库单「{title}」（{no}）已登记。详情：{link}',2,0,1,1,3,'','',0,NOW(),NOW()),
  (11434,'asset.dispose.approved','asset','资产中心','资产报废通知','资产报废审批通过：{title}','资产报废单「{title}」（{no}）审批已通过。详情：{link}',2,0,1,1,4,'','',0,NOW(),NOW());

SELECT 'service & asset approval/notice seed done' AS result;
