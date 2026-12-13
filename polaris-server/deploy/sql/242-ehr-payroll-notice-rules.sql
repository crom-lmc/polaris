-- 242 HR-财务发薪待办与消息规则（2026-12-13）
-- 业务待办：薪资核算单保存后给制单人发 ehr.payroll.todo，审批终审置读，删除随单移除。
-- 结果消息：发放成功 ehr.payroll.paid / 失败 ehr.payroll.failed（失败提醒制单人）。
-- 审批人侧「待我审批」仍由审批引擎 approval.task 通用规则负责，二者互不冲突。
-- 口径：channel=1（站内待办/消息）；固定 ID + INSERT IGNORE，可重复执行。执行库 settings。

USE settings;

INSERT IGNORE INTO cfg_notice_rule
  (id, code, app_code, module, name, title_tpl, content_tpl, channel, email, enabled, built_in, sort,
   receiver_account_ids, receiver_org_ids, deleted, created_at, updated_at)
VALUES
 (2129141000000000001,'ehr.payroll.todo','ehr','薪资核算','薪资核算单待办',
   '待办：薪资核算单 {bizNo}',
   '薪资核算单「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',
   1,0,1,1,81,'','',0,NOW(),NOW()),
 (2129141000000000002,'ehr.payroll.paid','ehr','薪资核算','发薪成功通知',
   '发薪完成：{bizNo}',
   '薪资核算单「{title}」（{bizNo}）已完成发放，应付/付款/凭证已生成。详情：{link}',
   1,0,1,1,82,'','',0,NOW(),NOW()),
 (2129141000000000003,'ehr.payroll.failed','ehr','薪资核算','发薪失败提醒',
   '发薪失败：{bizNo}',
   '薪资核算单「{title}」（{bizNo}）财务处理失败：{error}。请核查后重试。详情：{link}',
   1,0,1,1,83,'','',0,NOW(),NOW());

SELECT id, code, channel, enabled FROM cfg_notice_rule
WHERE code IN ('ehr.payroll.todo','ehr.payroll.paid','ehr.payroll.failed') ORDER BY id;
SELECT '242 ehr payroll notice rules done' AS result;
