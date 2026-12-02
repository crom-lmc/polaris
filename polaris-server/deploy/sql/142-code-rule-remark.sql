-- 单号配置备注：cfg_code_rule 增加持久化 remark 字段并回填业务单据说明。
-- 幂等：先备份，再按 information_schema 判断补列；回填只处理空备注，不覆盖人工维护值。
-- 执行前已备份 settings.cfg_code_rule 到 settings.bak_142_cfg_code_rule。

CREATE TABLE IF NOT EXISTS `settings`.`bak_142_cfg_code_rule` AS SELECT * FROM `settings`.`cfg_code_rule`;

SET @code_rule_remark_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'settings' AND TABLE_NAME = 'cfg_code_rule' AND COLUMN_NAME = 'remark'
);
SET @code_rule_ddl = IF(
  @code_rule_remark_exists = 0,
  'ALTER TABLE `settings`.`cfg_code_rule` ADD COLUMN `remark` varchar(255) NOT NULL DEFAULT '''' COMMENT ''业务单据说明，单号配置新增/编辑必填'' AFTER `table_name`',
  'SELECT 1'
);
PREPARE code_rule_stmt FROM @code_rule_ddl;
EXECUTE code_rule_stmt;
DEALLOCATE PREPARE code_rule_stmt;

UPDATE `settings`.`cfg_code_rule` r
SET r.`remark` = CASE r.`table_name`
    WHEN 'appr_instance' THEN '审批实例'
    WHEN 'ehr_resign_apply' THEN '离职申请'
    WHEN 'ehr_regularize_apply' THEN '转正申请'
    WHEN 'ehr_announcement' THEN '公告通知'
    WHEN 'ehr_interview' THEN '面试安排'
    WHEN 'ehr_candidate' THEN '候选人档案'
    WHEN 'ehr_job_post' THEN '招聘职位'
    WHEN 'ehr_offer' THEN '录用 Offer'
    WHEN 'ehr_candidate_comm' THEN '候选人沟通记录'
    WHEN 'ehr_leave' THEN '请假申请'
    WHEN 'ehr_overtime' THEN '加班申请'
    WHEN 'ehr_attendance_correction' THEN '考勤修正申请'
    WHEN 'ehr_leave_quota_adjust' THEN '假期额度调整'
    WHEN 'meeting_booking' THEN '会议室预定单'
    WHEN 'fin_expense' THEN '费用报销单'
    WHEN 'fin_other_expense' THEN '其他费用单'
    WHEN 'fin_payroll' THEN '工资单'
    WHEN 'fin_ar_ap' THEN '应收应付单'
    WHEN 'fin_voucher' THEN '会计凭证'
    WHEN 'fin_budget_adjust' THEN '预算调整单'
    WHEN 'fin_payment' THEN '付款单'
    WHEN 'contract_purchase_plan' THEN '采购计划'
    WHEN 'contract_header_purchase' THEN '采购合同'
    WHEN 'contract_acceptance' THEN '合同到货验收单'
    WHEN 'contract_project' THEN '业务项目档案'
    WHEN 'contract_header_sales' THEN '销售合同'
    WHEN 'contract_change_log' THEN '合同变更记录'
    WHEN 'contract_partner' THEN '往来单位（供应商/客户共用）'
    WHEN 'contract_payment_plan' THEN '收付款计划'
    WHEN 'contract_sign' THEN '合同到货签收单'
    WHEN 'contract_receipt_plan' THEN '销售收款计划'
    WHEN 'contract_partner_blacklist' THEN '往来单位黑名单'
    WHEN 'wiki_article' THEN '知识库文章'
    WHEN 'wiki_topic' THEN '知识库专题'
    WHEN 'svc_ticket' THEN '服务台工单'
    WHEN 'svc_todo' THEN '服务台待办'
    WHEN 'ast_asset_card' THEN '资产卡片'
    WHEN 'ast_inbound' THEN '资产入库单'
    WHEN 'ast_use' THEN '资产领用单'
    WHEN 'ast_consumable_out' THEN '低值易耗品出库单'
    WHEN 'ast_transfer' THEN '资产调拨单'
    WHEN 'ast_repair' THEN '资产维修单'
    WHEN 'ast_check' THEN '资产盘点单'
    WHEN 'ast_dispose' THEN '资产报废单'
    ELSE r.`remark`
END,
r.`updated_at` = NOW()
WHERE r.`deleted` = 0
  AND (r.`remark` IS NULL OR r.`remark` = '')
  AND r.`table_name` IN (
    'appr_instance','ehr_resign_apply','ehr_regularize_apply','ehr_announcement','ehr_interview',
    'ehr_candidate','ehr_job_post','ehr_offer','ehr_candidate_comm','ehr_leave','ehr_overtime',
    'ehr_attendance_correction','ehr_leave_quota_adjust','meeting_booking',
    'fin_expense','fin_other_expense','fin_payroll','fin_ar_ap','fin_voucher','fin_budget_adjust','fin_payment',
    'contract_purchase_plan','contract_header_purchase','contract_acceptance','contract_project',
    'contract_header_sales','contract_change_log','contract_partner','contract_payment_plan','contract_sign',
    'contract_receipt_plan','contract_partner_blacklist',
    'wiki_article','wiki_topic',
    'svc_ticket','svc_todo',
    'ast_asset_card','ast_inbound','ast_use','ast_consumable_out','ast_transfer','ast_repair','ast_check','ast_dispose'
  );

SELECT 'code_rule_remark' AS entity,
       SUM(CASE WHEN `remark` IS NULL OR `remark` = '' THEN 1 ELSE 0 END) AS empty_remark,
       COUNT(*) AS total
FROM `settings`.`cfg_code_rule`
WHERE `deleted` = 0;
