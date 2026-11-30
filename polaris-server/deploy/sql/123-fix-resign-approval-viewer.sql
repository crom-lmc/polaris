-- ============================================================
-- 123 修复：离职 / 减员演示审批单补当前演示账号（王浩然）的查看资格
-- 背景：EHR「离职申请」列表点「审批详情」显示「审批单不存在或无权限查看」，
--       并伴随「审批中心暂时不可用」提示。根因是 settings requireParticipant
--       只放行发起人 / 审批人 / 委托人：23 张离职减员审批单中，21 张发起人已是
--       王浩然，剩 2 张（均由 admin 账号发起）他不是参与者，详情接口返回 403。
-- 口径：只给这 2 张审批单的 HR 审批任务（step_seq=2）补 delegate_owner_id，
--       发起人 / 审批人 / 意见 / 步骤 / form_data 均不变；平台参与者规则不变。
--       后续真实审批单只要发起人不是王浩然也不会被本脚本覆盖。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本（106 上执行）
-- ============================================================
SET NAMES utf8mb4;

-- ============ 1. 备份（DDL 隐式提交，放事务外；IF NOT EXISTS 防重跑覆盖首次备份） ============
CREATE TABLE IF NOT EXISTS settings.bak_123_appr_task AS
SELECT t.* FROM settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id
WHERE i.biz_type IN ('ehr.resign', 'ehr.reduce')
  AND i.deleted = 0
  AND i.applicant_id = 2116367567649972226;

START TRANSACTION;

-- ============ 2. HR 审批任务补委托人 ============
UPDATE settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
SET t.delegate_owner_id = u.id,
    t.updated_at = NOW()
WHERE i.biz_type IN ('ehr.resign', 'ehr.reduce')
  AND i.deleted = 0
  AND i.applicant_id <> u.id
  AND t.step_seq = 2
  AND t.deleted = 0
  AND (t.delegate_owner_id IS NULL OR t.delegate_owner_id <> u.id);

COMMIT;

-- ============ 3. 复核 ============
SELECT 'target_instance' item, COUNT(*) n
FROM settings.appr_instance
WHERE biz_type IN ('ehr.resign', 'ehr.reduce')
  AND deleted = 0
  AND applicant_id = 2116367567649972226;

SELECT 'task_admin' item, COUNT(*) n
FROM settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
WHERE i.biz_type IN ('ehr.resign', 'ehr.reduce')
  AND i.deleted = 0
  AND i.applicant_id <> u.id
  AND t.step_seq = 2
  AND t.deleted = 0
  AND t.delegate_owner_id = u.id;

SELECT 'visible_all' item, COUNT(*) n
FROM settings.appr_instance i
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
WHERE i.biz_type IN ('ehr.resign', 'ehr.reduce')
  AND i.deleted = 0
  AND (i.applicant_id = u.id
       OR EXISTS (SELECT 1 FROM settings.appr_task t
                  WHERE t.instance_id = i.id
                    AND (t.approver_id = u.id OR t.delegate_owner_id = u.id)));

SELECT CASE WHEN (SELECT COUNT(*) FROM settings.appr_instance
                  WHERE biz_type IN ('ehr.resign', 'ehr.reduce')
                    AND deleted = 0
                    AND applicant_id = 2116367567649972226)
             = (SELECT COUNT(*) FROM settings.appr_task t
                JOIN settings.appr_instance i ON i.id = t.instance_id
                JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
                WHERE i.biz_type IN ('ehr.resign', 'ehr.reduce')
                  AND i.deleted = 0
                  AND i.applicant_id <> u.id
                  AND t.step_seq = 2
                  AND t.deleted = 0
                  AND t.delegate_owner_id = u.id)
            THEN 'PROD-OK' ELSE 'CHECK-FAIL' END AS result;
