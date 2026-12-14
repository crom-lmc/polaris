-- 257 薪资异动单据业务待办规则（2026-12-13）
-- 需求：新增的待审批业务（薪资异动）补制单人侧「业务待办」——单据保存后给制单人发
-- ehr.salary.change.todo，审批终审（通过/驳回/撤回）、作废后置读，删除随单移除；不补历史数据。
-- 现状澄清：审批人侧「待我审批」由审批引擎 approval.task 通用规则负责（已通）；
-- 本次补的是制单人侧的单据业务待办，与审批待办互不冲突。
-- 口径：channel=1（站内待办）；固定 ID + INSERT IGNORE，可重复执行。执行库 settings。

USE settings;

-- 备份（幂等：已存在则不再重复插）
CREATE TABLE IF NOT EXISTS `bak_257_cfg_notice_rule_salary_change` AS
SELECT * FROM `cfg_notice_rule` WHERE `code` = 'ehr.salary.change.todo' AND 1 = 0;
INSERT INTO `bak_257_cfg_notice_rule_salary_change`
SELECT r.* FROM `cfg_notice_rule` r
WHERE r.`code` = 'ehr.salary.change.todo'
  AND NOT EXISTS (
    SELECT 1 FROM `bak_257_cfg_notice_rule_salary_change` b WHERE b.`id` = r.`id`
  );

INSERT IGNORE INTO cfg_notice_rule
  (id, code, app_code, module, name, title_tpl, content_tpl, channel, email, enabled, built_in, sort,
   receiver_account_ids, receiver_org_ids, deleted, created_at, updated_at)
VALUES
 (2129141000000000005,'ehr.salary.change.todo','ehr','薪资管理','薪资异动待办',
   '待办：薪资异动 {bizNo}',
   '薪资异动单据「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',
   1,0,1,1,84,'','',0,NOW(),NOW());

-- 幂等修正：若历史存在同名规则但 channel 被改成消息，纠正回待办
UPDATE cfg_notice_rule SET `channel` = 1, `enabled` = 1, `module` = '薪资管理', `updated_at` = NOW()
WHERE `code` = 'ehr.salary.change.todo' AND `deleted` = 0 AND `channel` <> 1;

SELECT id, code, channel, enabled, module FROM cfg_notice_rule
WHERE code = 'ehr.salary.change.todo' AND deleted = 0;
SELECT '257 ehr salary change todo rule done' AS result;
