-- ============================================================
-- 127 修复：CMS 文章演示审批单补充当前演示账号（王浩然）的查看资格
-- 背景：120 造数为 125 篇 CMS 文章生成审批单，实例 applicant_id 固定为 admin，
--       两级审批任务是运营中心人员；settings 侧 requireParticipant 只允许
--       发起人 / 审批人 / 委托人查看；王浩然在内容管理点「查看审批」会 403，
--       前端统一审批抽屉显示「审批单不存在或无权查看」。
-- 口径：只改 120 造数固定 ID 段的 appr_task.delegate_owner_id（演示账号作为委托人），
--       审批人、审批意见、步骤、发起人、form_data 全部保持不变；
--       平台「非参与者不能看审批单」的规则不变，后续真实审批单不受影响。
-- 说明：delegate_owner_id 同时用于审批中心「我委托的」视图，因此该视图会列出这批
--       造数单；这是演示账号可查看性的代价，不影响审批动作与业务数据。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本（106 上执行）
-- ============================================================
SET NAMES utf8mb4;

-- ============ 0. 取当前演示账号 ============
SET @admin_id := (SELECT id FROM sso_ms.sso_account
                  WHERE username = 'wanghaoran' AND deleted = 0 LIMIT 1);

-- ============ 1. 备份（DDL 隐式提交，放事务外；IF NOT EXISTS 保证重跑不覆盖首次备份） ============
CREATE TABLE IF NOT EXISTS settings.bak_127_appr_task AS
SELECT * FROM settings.appr_task
WHERE instance_id BETWEEN 9000000000000000001 AND 9000000000000000125;

START TRANSACTION;

-- ============ 2. CMS 审批任务补委托人 ============
UPDATE settings.appr_task t
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
SET t.delegate_owner_id = u.id,
    t.updated_at = NOW()
WHERE t.instance_id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND t.deleted = 0
  AND (t.delegate_owner_id IS NULL OR t.delegate_owner_id <> u.id);

COMMIT;

-- ============ 3. 复核 ============
SELECT 'task_total' item, COUNT(*) n
FROM settings.appr_task
WHERE instance_id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND deleted = 0;

SELECT 'task_admin' item, COUNT(*) n
FROM settings.appr_task t
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
WHERE t.instance_id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND t.deleted = 0
  AND t.delegate_owner_id = u.id;

SELECT 'inst_total' item, COUNT(*) n
FROM settings.appr_instance
WHERE biz_type = 'cms.article_publish'
  AND id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND deleted = 0;

SELECT 'inst_visible' item, COUNT(DISTINCT t.instance_id) n
FROM settings.appr_task t
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
WHERE t.instance_id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND t.deleted = 0
  AND t.delegate_owner_id = u.id;

SELECT CASE WHEN
       (SELECT COUNT(*) FROM settings.appr_task
         WHERE instance_id BETWEEN 9000000000000000001 AND 9000000000000000125
           AND deleted = 0) = 250
   AND (SELECT COUNT(*) FROM settings.appr_task t
         JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
         WHERE t.instance_id BETWEEN 9000000000000000001 AND 9000000000000000125
           AND t.deleted = 0 AND t.delegate_owner_id = u.id) = 250
   AND (SELECT COUNT(*) FROM settings.appr_instance
         WHERE biz_type = 'cms.article_publish'
           AND id BETWEEN 9000000000000000001 AND 9000000000000000125
           AND deleted = 0) = 125
   AND (SELECT COUNT(DISTINCT t.instance_id) FROM settings.appr_task t
         JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
         WHERE t.instance_id BETWEEN 9000000000000000001 AND 9000000000000000125
           AND t.deleted = 0 AND t.delegate_owner_id = u.id) = 125
       THEN 'PROD-OK' ELSE 'CHECK-FAIL' END AS result;
