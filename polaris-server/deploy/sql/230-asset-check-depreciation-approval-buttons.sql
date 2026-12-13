-- 230 盘点/折旧审批按钮与待办口径（2026-12-13）
-- 目标：新增审批业务（盘点、折旧）与领用/报废保持同一审批交互口径：
--       列表/详情可「查看审批」，发起人可「撤回审批」，审批任务自动生成待办。
-- 口径：
--   1) 查看审批：按 bizType+bizId 反查实例ID（业务表 approval_instance_id），复用审批中心同款详情抽屉；
--   2) 撤回审批：仅流程进行中（appr_instance.status=0）且是发起人可见；账号中心透传 settings 引擎做服务端二次校验；
--      撤回回调 result=3 走既有 !pass 分支，业务单据回到 REJECTED（可修改重提/删除），与领用/报废一致；
--   3) 待办：沿用 settings.ApprovalEngine 的通用规则 approval.task（channel=1 待办），按任务审批人精确下发；
--      门户/消息中心待办源已是 appr_task，无需为资产新业务另建待办表或接口。
-- 幂等：权限点固定 ID + INSERT IGNORE；角色授权 INSERT IGNORE；规则仅纠正启用状态。

-- ---------- 1. 审批按钮权限点 ----------
-- 报废详情此前前端已在用 asset:dispose:list:approval-detail，但权限树漏建，一并补齐。
INSERT IGNORE INTO sso_ms.sso_permission
  (id, code, name, type, parent_id, sort, remark, created_at, updated_at, deleted, app_code)
VALUES
 (202612130000000105,'asset:dispose:list:approval-detail','查看报废审批',2,202612090000000150,6,'',NOW(),NOW(),0,'asset'),
 (202612130000000114,'asset:check:list:approval-detail','查看盘点审批',2,202612090000000148,6,'',NOW(),NOW(),0,'asset'),
 (202612130000000115,'asset:check:withdraw','撤回盘点审批',2,202612090000000148,7,'',NOW(),NOW(),0,'asset'),
 (202612130000000124,'asset:depreciation:list:approval-detail','查看折旧审批',2,202612090000000141,6,'',NOW(),NOW(),0,'asset'),
 (202612130000000125,'asset:depreciation:withdraw','撤回折旧审批',2,202612090000000141,7,'',NOW(),NOW(),0,'asset');

-- ---------- 2. 角色授权 ----------
-- 入口显隐由前端按「权限 + 审批中 + 发起人」控制；真正的发起人/状态校验在账号中心 + settings 引擎。
INSERT IGNORE INTO sso_ms.sso_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sso_ms.sso_role r
JOIN sso_ms.sso_permission p
WHERE r.code IN ('SUPER_ADMIN','ASSET_ADMIN','ASSET_STAFF','EMPLOYEE_SELF')
  AND r.deleted = 0 AND p.deleted = 0
  AND p.code IN (
    'asset:dispose:list:approval-detail',
    'asset:check:list:approval-detail','asset:check:withdraw',
    'asset:depreciation:list:approval-detail','asset:depreciation:withdraw');

-- ---------- 3. 审批待办规则兜底 ----------
-- 新业务 bizType 以 asset. 开头，审批引擎 notifyApprover 统一用 approval.task 下发待办；
-- 这里只保证该规则为启用待办渠道，不按业务重复建规则。
UPDATE settings.cfg_notice_rule
SET channel = 1, enabled = 1, updated_at = NOW()
WHERE code = 'approval.task' AND deleted = 0 AND (channel <> 1 OR enabled <> 1);

-- ---------- 4. 校验 ----------
SELECT id, code, name, parent_id, sort FROM sso_ms.sso_permission
WHERE code IN (
  'asset:dispose:list:approval-detail',
  'asset:check:list:approval-detail','asset:check:withdraw',
  'asset:depreciation:list:approval-detail','asset:depreciation:withdraw')
ORDER BY id;

SELECT r.code, COUNT(*) cnt
FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_role r ON r.id = rp.role_id AND r.deleted = 0
JOIN sso_ms.sso_permission p ON p.id = rp.permission_id AND p.deleted = 0
WHERE p.code IN (
  'asset:dispose:list:approval-detail',
  'asset:check:list:approval-detail','asset:check:withdraw',
  'asset:depreciation:list:approval-detail','asset:depreciation:withdraw')
GROUP BY r.code ORDER BY r.code;

SELECT id, code, name, channel, enabled FROM settings.cfg_notice_rule
WHERE code = 'approval.task' AND deleted = 0;

SELECT '230 asset check & depreciation approval buttons done' AS result;
