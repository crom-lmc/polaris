-- 214 资产领用审批委托可见性：demo 账号 wanghaoran(2119703016825098241) 不是资产领用单的申请人/审批人，
-- 参与者校验（requireParticipant：申请人 or 审批人 or 委托人）挡住，点「审批详情」显示「审批单不存在或无权限查看」。
-- 只在历史造数审批任务上补委托字段（与 contract.plan/project/purchase/sales 口径一致），不放宽 requireParticipant、
-- 不改申请人和审批人。报废审批同入口同根因，一并覆盖。幂等：只更新 delegate_owner_id 为空的任务。
USE settings;

UPDATE appr_task t
JOIN appr_instance a ON a.id = t.instance_id AND a.deleted = 0
SET t.delegate_owner_id = 2119703016825098241,
    t.delegate_owner_name = '王浩然',
    t.updated_at = NOW()
WHERE t.deleted = 0
  AND (t.delegate_owner_id IS NULL OR t.delegate_owner_id = 0)
  AND a.biz_type IN ('asset.use.approve', 'asset.dispose.approve')
  AND a.applicant_id <> 2119703016825098241;

-- 复核：资产类审批任务应全部有王浩然委托（申请人是王浩然的无需委托，本身可见）
SELECT a.biz_type, COUNT(t.id) tasks,
       SUM(CASE WHEN t.delegate_owner_id = 2119703016825098241 THEN 1 ELSE 0 END) whr_tasks
FROM appr_instance a JOIN appr_task t ON t.instance_id = a.id AND t.deleted = 0
WHERE a.deleted = 0 AND a.biz_type IN ('asset.use.approve', 'asset.dispose.approve')
GROUP BY a.biz_type;
