-- 234 资产三类单据业务待办规则（2026-12-13）
-- 需求：新增的三个审批业务单据（盘点/折旧/报废）要和合同计划/合同一样有业务待办：
--       单据保存后给制单人发一条 xxx.todo 待办，审批终审通过/驳回/撤回后置读，删除随单移除。
-- 口径：业务待办走独立的 todo 命名空间 bizType（asset.todo.*），与审批模板 bizType（asset.*.approve）区分；
--       审批人侧「待我审批」仍由审批引擎的 approval.task 通用规则负责，二者互不冲突。
-- 幂等：固定 ID + INSERT IGNORE，可重复执行。执行库：settings。

INSERT IGNORE INTO settings.cfg_notice_rule
  (id, code, app_code, module, name, title_tpl, content_tpl, channel, email, enabled, built_in, sort,
   receiver_account_ids, receiver_org_ids, deleted, created_at, updated_at)
VALUES
 (2129111000000000001,'asset.check.todo','asset','资产中心','盘点单待办',
   '待办：盘点单 {bizNo}',
   '盘点单「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',
   1,0,1,1,71,'','',0,NOW(),NOW()),
 (2129111000000000002,'asset.depreciation.todo','asset','资产中心','折旧单待办',
   '待办：折旧单 {bizNo}',
   '折旧单「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',
   1,0,1,1,72,'','',0,NOW(),NOW()),
 (2129111000000000003,'asset.dispose.todo','asset','资产中心','报废单待办',
   '待办：报废单 {bizNo}',
   '报废单「{title}」（{bizNo}）已保存，申请人：{applicantName}。请及时处理。详情：{link}',
   1,0,1,1,73,'','',0,NOW(),NOW());

-- 校验
SELECT id, code, app_code, channel, enabled FROM settings.cfg_notice_rule
WHERE code IN ('asset.check.todo','asset.depreciation.todo','asset.dispose.todo') ORDER BY id;
SELECT '234 asset doc todo rules done' AS result;
