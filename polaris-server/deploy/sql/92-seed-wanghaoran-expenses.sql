-- ============================================================
-- 92-seed-wanghaoran-expenses.sql  给王浩然报销单补审批任务（幂等）
-- 背景：报销列表改为「普通员工只看自己、财务/超管看全部」后需要王浩然名下报销单可核验。
--       王浩然 6 条报销单（101~106）及 5 条审批实例（537~541）此前已存在于生产，
--       但实例 537~541 的审批任务（appr_task）缺失，点「审批信息」看不到审批人步骤。
--       本脚本按 finance_expense_default 模板（源实例 431 的 2 步）给这 5 个实例补 10 条 task。
-- 幂等：固定任务 ID + INSERT IGNORE，重复执行不产生新行；已存在不覆盖。
-- 执行：mysql --default-character-set=utf8mb4 settings < 本文件（默认库=settings）
-- 备份：执行前备份 settings.appr_task
-- ============================================================
SET NAMES utf8mb4;
SET @rn := 0;

INSERT IGNORE INTO `appr_task`
(`id`,`instance_id`,`step_seq`,`step_name`,`node_id`,`node_seq`,`node_name`,`approver_id`,`approver_name`,`approver_source`,`delegate_owner_id`,`delegate_owner_name`,`task_kind`,`status`,`approve_mode`,`seq_in_node`,`opinion`,`acted_at`,`due_at`,`deleted`,`created_at`,`updated_at`,`parent_node_id`,`branch_path`,`depth`)
SELECT
 2801000000000001040 + (@rn := @rn + 1),
 inst.new_id, t.step_seq, t.step_name, t.node_id, t.node_seq, t.node_name, t.approver_id, t.approver_name, t.approver_source,
 t.delegate_owner_id, t.delegate_owner_name, t.task_kind,
 CASE WHEN inst.fin_status IN ('PAID','REJECTED') THEN 2 ELSE 1 END,
 t.approve_mode, t.seq_in_node, t.opinion, t.acted_at, t.due_at,
 0, t.created_at, t.updated_at, t.parent_node_id, t.branch_path, t.depth
FROM (
  SELECT 2800000000000000537 AS new_id, 'PAID' AS fin_status UNION ALL
  SELECT 2800000000000000538, 'POSTED' UNION ALL
  SELECT 2800000000000000539, 'APPROVED' UNION ALL
  SELECT 2800000000000000540, 'PENDING' UNION ALL
  SELECT 2800000000000000541, 'REJECTED'
) inst
JOIN `appr_task` t ON t.instance_id = 2800000000000000431 AND t.deleted = 0;
