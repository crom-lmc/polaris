-- 283: 删除 2026-11 薪资核算单 PAY-202611-2119 及其上下游全链路数据
-- 背景：该单由真实发薪闭环生成，社保分项 social_detail 因保存逻辑缺陷被清空（分项展示全 0），
--       且应付单被错写进付款表产生 2 行付款单。逻辑修复后删除本单，次日重新生成。
-- 策略：先建备份表（幂等：已存在则跳过），再按精确 id/no 物理删除；重复执行安全。
-- 目标单：payroll_id=2132499316243103745, no=PAY-202611-2119, period=2026-11
--         审批实例=2132499325930504193, appr_no=SP-20261214-004022
--         付款单=FK-20261214-900006 / FK-20261214-900007
--         凭证=PZ-20261214-000008 / PZ-20261214-000009

-- ============ 1. 备份（CREATE TABLE IF NOT EXISTS，重复执行不覆盖原始备份） ============
CREATE TABLE IF NOT EXISTS ehr.bak_283_ehr_payroll AS
  SELECT * FROM ehr.ehr_payroll WHERE no = 'PAY-202611-2119';
CREATE TABLE IF NOT EXISTS ehr.bak_283_ehr_payroll_item AS
  SELECT * FROM ehr.ehr_payroll_item WHERE payroll_id = 2132499316243103745;

CREATE TABLE IF NOT EXISTS settings.bak_283_appr_instance AS
  SELECT * FROM settings.appr_instance WHERE id = 2132499325930504193;
CREATE TABLE IF NOT EXISTS settings.bak_283_appr_task AS
  SELECT * FROM settings.appr_task WHERE instance_id = 2132499325930504193;
CREATE TABLE IF NOT EXISTS settings.bak_283_appr_action AS
  SELECT * FROM settings.appr_action WHERE instance_id = 2132499325930504193;
CREATE TABLE IF NOT EXISTS settings.bak_283_notice_message AS
  SELECT * FROM settings.notice_message
  WHERE biz_id = '2132499316243103745' OR biz_no = 'PAY-202611-2119';

CREATE TABLE IF NOT EXISTS polaris_finance.bak_283_fin_payment AS
  SELECT * FROM polaris_finance.fin_payment
  WHERE no IN ('FK-20261214-900006', 'FK-20261214-900007');
CREATE TABLE IF NOT EXISTS polaris_finance.bak_283_fin_voucher AS
  SELECT * FROM polaris_finance.fin_voucher
  WHERE no IN ('PZ-20261214-000008', 'PZ-20261214-000009');

-- ============ 2. 删除 ============
-- 财务：付款单、凭证（按单号）
DELETE FROM polaris_finance.fin_payment
 WHERE no IN ('FK-20261214-900006', 'FK-20261214-900007');
DELETE FROM polaris_finance.fin_voucher
 WHERE no IN ('PZ-20261214-000008', 'PZ-20261214-000009');

-- 审批中心：动作、任务、实例、通知（按实例 id / 业务单号）
DELETE FROM settings.appr_action WHERE instance_id = 2132499325930504193;
DELETE FROM settings.appr_task   WHERE instance_id = 2132499325930504193;
DELETE FROM settings.appr_instance WHERE id = 2132499325930504193;
DELETE FROM settings.notice_message
 WHERE biz_id = '2132499316243103745' OR biz_no = 'PAY-202611-2119';

-- EHR：明细、主单
DELETE FROM ehr.ehr_payroll_item WHERE payroll_id = 2132499316243103745;
DELETE FROM ehr.ehr_payroll WHERE id = 2132499316243103745;

-- ============ 3. 验证（全部应为 0） ============
SELECT 'payroll' t, COUNT(*) c FROM ehr.ehr_payroll WHERE no='PAY-202611-2119'
UNION ALL SELECT 'payroll_item', COUNT(*) FROM ehr.ehr_payroll_item WHERE payroll_id=2132499316243103745
UNION ALL SELECT 'appr_instance', COUNT(*) FROM settings.appr_instance WHERE id=2132499325930504193
UNION ALL SELECT 'appr_task', COUNT(*) FROM settings.appr_task WHERE instance_id=2132499325930504193
UNION ALL SELECT 'appr_action', COUNT(*) FROM settings.appr_action WHERE instance_id=2132499325930504193
UNION ALL SELECT 'notice', COUNT(*) FROM settings.notice_message WHERE biz_id='2132499316243103745' OR biz_no='PAY-202611-2119'
UNION ALL SELECT 'fin_payment', COUNT(*) FROM polaris_finance.fin_payment WHERE no IN ('FK-20261214-900006','FK-20261214-900007')
UNION ALL SELECT 'fin_voucher', COUNT(*) FROM polaris_finance.fin_voucher WHERE no IN ('PZ-20261214-000008','PZ-20261214-000009');
