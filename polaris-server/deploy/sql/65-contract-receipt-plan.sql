-- 销售合同收款计划：contract_payment_plan 加 direction 区分收/付款，配套 SK 单号与收款审批模板（2026-11-28）
-- 口径：销售合同按收款节点建收款计划（SK 单），发起审批（contract.receipt / contract.receipt.senior），
--       终审通过后财务按该收款计划剩余额度建应收单；验收通过不再自动推应收。
-- 复用 contract_payment_plan 表：所有查询按合同号 / 单号过滤，一个合同只有一种类型，天然隔离。
-- 幂等：加列 / 回填 / INSERT IGNORE 均可重复执行。

USE `polaris_contract`;

-- 1) direction 列：PURCHASE=付款计划（存量），SALES=收款计划
DROP PROCEDURE IF EXISTS `sp_add_payment_plan_direction`;
DELIMITER $$
CREATE PROCEDURE `sp_add_payment_plan_direction`()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA='polaris_contract' AND TABLE_NAME='contract_payment_plan' AND COLUMN_NAME='direction') THEN
    ALTER TABLE `contract_payment_plan`
      ADD COLUMN `direction` varchar(16) NOT NULL DEFAULT 'PURCHASE' COMMENT 'PURCHASE=付款计划/SK收款计划方向=SALES'
      AFTER `contract_no`;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                 WHERE TABLE_SCHEMA='polaris_contract' AND TABLE_NAME='contract_payment_plan' AND INDEX_NAME='idx_plan_direction') THEN
    ALTER TABLE `contract_payment_plan` ADD KEY `idx_plan_direction` (`direction`,`contract_no`,`deleted`);
  END IF;
END$$
DELIMITER ;
CALL `sp_add_payment_plan_direction`();
DROP PROCEDURE IF EXISTS `sp_add_payment_plan_direction`;

-- 存量回填：旧付款计划按合同类型补 direction（默认 PURCHASE，销售合同存量 FK 单纠正为 SALES）
UPDATE `polaris_contract`.`contract_payment_plan` p
   SET p.`direction` = 'SALES'
 WHERE p.`direction` = 'PURCHASE'
   AND EXISTS (SELECT 1 FROM `polaris_contract`.`contract_header` h
                WHERE h.`no` = p.`contract_no` AND h.`type` = 'SALES');

USE `settings`;

-- 2) 收款计划单号规则 SK-yyyy-XXXXXX（id 11419，table_name=contract_receipt_plan 独立规则，物理仍写 contract_payment_plan）
INSERT IGNORE INTO `cfg_code_rule`
  (`id`,`app_code`,`table_name`,`prefix`,`separator_char`,`seq_length`,`pad_zero`,`reset_monthly`,`start_no`,`date_format`,`expr_format`,`last_no`,`last_period`,`deleted`,`created_at`,`updated_at`)
VALUES
  (11419,'contract','contract_receipt_plan','SK','-',6,1,0,1,'yyyy','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW());

-- 3) 收款审批升级线埋点（复用付款档位口径，独立配置）
INSERT IGNORE INTO `cfg_embed_point`
  (`id`,`code`,`app_code`,`module`,`name`,`value`,`built_in`,`sort`,`deleted`,`created_at`,`updated_at`)
VALUES
  (2026112600000000028,'contract.receipt.approval-amount','contract','合同管理','收款计划审批升级线','50000',1,9,0,NOW(),NOW());

-- 4) 收款计划审批模板：部门负责人 → 财务中心负责人；超升级线加总经理终审
INSERT IGNORE INTO `cfg_approval_template`
  (`id`,`code`,`name`,`app_code`,`biz_type`,`biz_name`,`enabled`,`version`,`remark`,`deleted`,`created_at`,`updated_at`)
VALUES
  (9027,'contract_receipt_default','收款计划审批流程','contract','contract.receipt','收款计划',1,1,'部门负责人 → 财务中心负责人',0,NOW(),NOW()),
  (9028,'contract_receipt_senior','收款计划审批流程（超金额档位）','contract','contract.receipt.senior','收款计划',1,1,'部门负责人 → 财务中心负责人 → 总经理终审',0,NOW(),NOW());

INSERT IGNORE INTO `cfg_approval_step`
  (`id`,`template_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`reject_action`,`deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`,`ui_kind`,`sla_hours`)
VALUES
  (9201,9027,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9202,9027,2,'财务中心审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9203,9028,1,'部门审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9204,9028,2,'财务中心审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (9205,9028,3,'总经理终审','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24);

INSERT IGNORE INTO `cfg_approval_node`
  (`id`,`template_id`,`step_id`,`seq`,`name`,`condition_expr`,`condition_desc`,`approvers`,`approve_mode`,`allow_self`,`skip_same`,`on_empty`,`timeout_hours`,`deleted`,`created_at`,`updated_at`,`is_fallback`,`child_chain`)
VALUES
  (9301,9027,9201,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9302,9027,9202,2,'财务中心负责人','','','[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9303,9028,9203,1,'部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9304,9028,9204,2,'财务中心负责人','','','[{"type":"ORG_LEADER_BY_NAME","code":"财务中心"}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (9305,9028,9205,3,'总经理','','','[{"type":"ORG_LEADER_BY_NAME","code":"晨星科技集团"}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0);

-- 5) 校验
SELECT 'receipt_plan_config' AS `entity`,
       (SELECT COUNT(*) FROM `polaris_contract`.`contract_payment_plan` WHERE `direction`='SALES') AS `sales_plans`,
       (SELECT COUNT(*) FROM `settings`.`cfg_code_rule` WHERE `table_name`='contract_receipt_plan' AND `deleted`=0) AS `sk_rule`,
       (SELECT COUNT(*) FROM `settings`.`cfg_approval_template` WHERE `biz_type` IN ('contract.receipt','contract.receipt.senior') AND `deleted`=0) AS `templates`,
       (SELECT COUNT(*) FROM `settings`.`cfg_approval_node` WHERE `template_id` IN (9027,9028) AND `deleted`=0) AS `nodes`;
