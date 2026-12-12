-- 批次 220：财务中心单据待办规则（费用报销 / 应收应付）
-- 业务侧保存单据后按 ruleCode 发待办给制单人；审批终审回调置读；单据删除随单移除。
-- 规则必须先在配置中心登记，否则 NoticeService.send() 直接跳过。
-- 幂等：INSERT IGNORE + 固定 ID 与 code；执行前备份相关规则行。
USE settings;

CREATE TABLE IF NOT EXISTS bak_220_cfg_notice_rule AS
SELECT * FROM cfg_notice_rule WHERE 1 = 0;

INSERT INTO bak_220_cfg_notice_rule
SELECT r.* FROM cfg_notice_rule r
WHERE r.code IN ('finance.expense.todo', 'finance.ar-ap.todo')
  AND NOT EXISTS (SELECT 1 FROM bak_220_cfg_notice_rule b WHERE b.id = r.id);

INSERT IGNORE INTO `cfg_notice_rule`
(`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`) VALUES
(11451,'finance.expense.todo','finance','财务中心','费用报销待办','待办：费用报销 {bizNo}','费用报销「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',1,0,1,1,13,'','',0,NOW(),NOW()),
(11452,'finance.ar-ap.todo','finance','财务中心','应收应付待办','待办：应收应付 {bizNo}','应收应付单「{title}」（{bizNo}）已保存，制单人：{applicantName}。请及时处理。详情：{link}',1,0,1,1,14,'','',0,NOW(),NOW());

SELECT `id`,`code`,`name`,`channel`,`enabled` FROM cfg_notice_rule
WHERE `code` IN ('finance.expense.todo','finance.ar-ap.todo');
