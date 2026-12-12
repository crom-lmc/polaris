-- 批次 219：合同平台单据待办规则（采购计划 / 合同 / 收付款计划）
-- 业务侧保存单据后按 ruleCode 发待办给制单人；审批终审回调置读；单据删除随单移除。
-- 规则必须先在配置中心登记，否则 NoticeService.send() 直接跳过。
-- 幂等：INSERT IGNORE + 固定 ID 与 code；执行前备份相关规则行。
USE settings;

CREATE TABLE IF NOT EXISTS bak_219_cfg_notice_rule AS
SELECT * FROM cfg_notice_rule WHERE 1 = 0;

INSERT INTO bak_219_cfg_notice_rule
SELECT r.* FROM cfg_notice_rule r
WHERE r.code IN ('contract.plan.todo', 'contract.contract.todo', 'contract.payment-plan.todo')
  AND NOT EXISTS (SELECT 1 FROM bak_219_cfg_notice_rule b WHERE b.id = r.id);

INSERT IGNORE INTO `cfg_notice_rule`
(`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`) VALUES
(11441,'contract.plan.todo','contract','合同平台','采购计划待办','待办：采购计划 {bizNo}','采购计划「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',1,0,1,1,10,'','',0,NOW(),NOW()),
(11442,'contract.contract.todo','contract','合同平台','合同待办','待办：合同 {bizNo}','合同「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',1,0,1,1,11,'','',0,NOW(),NOW()),
(11443,'contract.payment-plan.todo','contract','合同平台','收付款计划待办','待办：收付款计划 {bizNo}','收付款计划「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',1,0,1,1,12,'','',0,NOW(),NOW());

SELECT `id`,`code`,`name`,`channel`,`enabled` FROM cfg_notice_rule
WHERE `code` IN ('contract.plan.todo','contract.contract.todo','contract.payment-plan.todo');
