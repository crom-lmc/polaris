-- 87-clean-finance-contract-bizdata.sql
-- 清理「王浩然」创建的财务/合同业务数据，为 2022-2026 全模块造数让路。
-- 删除范围（用户确认）：财务/合同业务单据 + 项目 + 相关审批单 + 相关通知消息。
-- 保留：往来单位/物料/分类/会计科目/预算科目等主数据；EHR/CMS/会议/招聘/调度等其他模块数据。
-- 执行前必须已备份：polaris_finance / polaris_contract 全库，以及 settings 的
--   appr_instance/appr_task/appr_action/appr_callback/notice_message/notice_attachment。
-- 注意：含跨库多表 DELETE，执行时须带默认库（如 mysql settings < 本文件），否则报 1046 No database selected。

-- ============ 1. 财务业务单据（现有全部为王浩然创建） ============
DELETE FROM `polaris_finance`.`fin_ar_ap`;
DELETE FROM `polaris_finance`.`fin_budget`;
DELETE FROM `polaris_finance`.`fin_expense`;
DELETE FROM `polaris_finance`.`fin_payment`;
DELETE FROM `polaris_finance`.`fin_voucher`;

-- ============ 2. 合同业务单据（现有全部为王浩然创建） ============
-- 先删明细子表，再删主表
DELETE FROM `polaris_contract`.`contract_acceptance`;
DELETE FROM `polaris_contract`.`contract_sign`;
DELETE FROM `polaris_contract`.`contract_payment_plan`;
DELETE FROM `polaris_contract`.`contract_payment_term`;
DELETE FROM `polaris_contract`.`contract_item`;
DELETE FROM `polaris_contract`.`contract_purchase_plan_item`;
DELETE FROM `polaris_contract`.`contract_purchase_plan`;
DELETE FROM `polaris_contract`.`contract_header`;
DELETE FROM `polaris_contract`.`contract_change_log`;
-- 项目（用户确认连项目一起删，重新生成含 2022-2026 年份）
DELETE FROM `polaris_contract`.`contract_project`;

-- ============ 3. 财务/合同相关审批单 ============
-- 先删关联子表（按 instance_id 关联 contract.*/finance.* 审批实例）
DELETE a FROM `settings`.`appr_action` a
  JOIN `settings`.`appr_instance` i ON i.id = a.instance_id
  WHERE i.biz_type LIKE 'contract.%' OR i.biz_type LIKE 'finance.%';
DELETE t FROM `settings`.`appr_task` t
  JOIN `settings`.`appr_instance` i ON i.id = t.instance_id
  WHERE i.biz_type LIKE 'contract.%' OR i.biz_type LIKE 'finance.%';
DELETE c FROM `settings`.`appr_callback` c
  JOIN `settings`.`appr_instance` i ON i.id = c.instance_id
  WHERE i.biz_type LIKE 'contract.%' OR i.biz_type LIKE 'finance.%';
DELETE FROM `settings`.`appr_instance`
  WHERE biz_type LIKE 'contract.%' OR biz_type LIKE 'finance.%';

-- ============ 4. 相关通知消息（审批中心的合同/财务类，及业务单据通知） ============
DELETE n FROM `settings`.`notice_message` n
  WHERE n.biz_type LIKE 'contract.%' OR n.biz_type LIKE 'finance.%';
DELETE na FROM `settings`.`notice_attachment` na
  WHERE NOT EXISTS (SELECT 1 FROM `settings`.`notice_message` n WHERE n.id = na.notice_id);

-- ============ 复核 ============
SELECT 'fin_ar_ap' t, COUNT(*) c FROM `polaris_finance`.`fin_ar_ap`
UNION ALL SELECT 'fin_budget', COUNT(*) FROM `polaris_finance`.`fin_budget`
UNION ALL SELECT 'fin_expense', COUNT(*) FROM `polaris_finance`.`fin_expense`
UNION ALL SELECT 'fin_payment', COUNT(*) FROM `polaris_finance`.`fin_payment`
UNION ALL SELECT 'fin_voucher', COUNT(*) FROM `polaris_finance`.`fin_voucher`
UNION ALL SELECT 'contract_header', COUNT(*) FROM `polaris_contract`.`contract_header`
UNION ALL SELECT 'contract_project', COUNT(*) FROM `polaris_contract`.`contract_project`
UNION ALL SELECT 'contract_partner_keep', COUNT(*) FROM `polaris_contract`.`contract_partner`
UNION ALL SELECT 'contract_material_keep', COUNT(*) FROM `polaris_contract`.`contract_material`
UNION ALL SELECT 'appr_instance_keep', COUNT(*) FROM `settings`.`appr_instance`
UNION ALL SELECT 'notice_message_keep', COUNT(*) FROM `settings`.`notice_message`;
