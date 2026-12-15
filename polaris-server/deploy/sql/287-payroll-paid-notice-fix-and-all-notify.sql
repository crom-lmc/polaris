-- 287 修正发薪完成通知规则 + 新增全员薪资发放提醒
-- 问题1：ehr.payroll.paid 原 channel=1（站内待办），导致「发薪完成」作为未读待办挂在待办页且不会自动消除；
--        它是结果通知，应为 channel=2（站内消息）。
-- 问题2：新增 ehr.payroll.paid.all 规则，发薪成功后群发给全员（在职+已开户员工）「XX月薪资已发放，请查收！」。
-- 口径：固定 ID + INSERT IGNORE，channel 用 UPDATE 幂等修正；执行库 settings。

USE settings;

-- 1) 发薪成功通知改为「站内消息」（channel=2），不再生成待办
UPDATE cfg_notice_rule
SET channel=2,
    title_tpl='发薪完成：{bizNo}',
    content_tpl='薪资核算单「{title}」（{bizNo}）已完成发放，应付/付款/凭证已生成。详情：{link}',
    updated_at=NOW()
WHERE code='ehr.payroll.paid' AND channel<>2;

-- 2) 新增全员薪资发放提醒规则（channel=2 站内消息）
-- 接收人由业务方 sendBatch 时按「在职+已开户」全员解析（规则 receiver 留空即全员口径）。
INSERT IGNORE INTO cfg_notice_rule
  (id, code, app_code, module, name, title_tpl, content_tpl, channel, email, enabled, built_in, sort,
   receiver_account_ids, receiver_org_ids, deleted, created_at, updated_at)
VALUES
 (2129141000000000007,'ehr.payroll.paid.all','ehr','薪资中心','薪资发放全员提醒',
   '{period} 薪资已发放',
   '{period} 薪资已发放，请查收！详情：{link}',
   2,0,1,1,84,'','',0,NOW(),NOW());

-- 3) 存量修正：把历史误生成为待办(kind=1)的「发薪完成」改成站内消息(kind=2)，避免继续挂在待办页
-- 仅处理 ehr.payroll.result 业务类型、title 以「发薪完成」开头、仍未读的待办。
UPDATE notice_message
SET kind=2, updated_at=NOW()
WHERE biz_type='ehr.payroll.result' AND kind=1 AND title LIKE '发薪完成%';

SELECT code, channel, name FROM cfg_notice_rule
WHERE code IN ('ehr.payroll.paid','ehr.payroll.paid.all','ehr.payroll.failed') ORDER BY id;
SELECT '287 payroll paid notice fix done' AS result;
