-- ============================================================
-- 330 修复：12/29 补录的 4 张转正审批单补演示账号（王浩然）查看资格
-- 背景：4 名到期转正人员已走真实接口完成转正，审批实例 / 任务 / 回调均完整，
--       但发起人是员工本人、审批人是部门负责人与 HR（李明），王浩然不是参与者。
--       EHR「转正申请」列表点「查看审批」被 settings requireParticipant 拦截，
--       前端显示「审批单不存在或无权查看」并伴随「审批中心暂时不可用」。
-- 口径：与 122/123/127/211/214 一致，不放宽 requireParticipant，只给对应 HR
--       审批任务（step_seq=2）补 delegate_owner_id；发起人 / 审批人 / 意见 /
--       步骤 / form_data 全部不变。按创建时间窗口 + 委托值判重，可幂等重跑。
-- 执行：mysql --default-character-set=utf8mb4 < 本脚本（106 上执行）
-- ============================================================
SET NAMES utf8mb4;

-- ============ 1. 备份（DDL 隐式提交，放事务外；IF NOT EXISTS 防重跑覆盖首次备份） ============
CREATE TABLE IF NOT EXISTS settings.bak_330_appr_task AS
SELECT t.* FROM settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id
JOIN ehr.ehr_regularize_apply a ON CAST(a.id AS CHAR) = i.biz_id
WHERE i.biz_type = 'ehr.regularize'
  AND i.deleted = 0
  AND i.created_at >= '2026-12-29 16:00:00'
  AND t.step_seq = 2
  AND t.deleted = 0;

START TRANSACTION;

-- ============ 2. HR 审批任务补委托人 ============
UPDATE settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id
JOIN ehr.ehr_regularize_apply a ON CAST(a.id AS CHAR) = i.biz_id
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
SET t.delegate_owner_id = u.id,
    t.updated_at = NOW()
WHERE i.biz_type = 'ehr.regularize'
  AND i.deleted = 0
  AND i.created_at >= '2026-12-29 16:00:00'
  AND i.applicant_id <> u.id
  AND t.step_seq = 2
  AND t.deleted = 0
  AND (t.delegate_owner_id IS NULL OR t.delegate_owner_id <> u.id);

COMMIT;

-- ============ 3. 复核：214 张转正申请对应审批单必须全部可见 ============
SELECT 'apply_with_inst' item, COUNT(*) n
FROM settings.appr_instance i
WHERE i.biz_type = 'ehr.regularize'
  AND i.deleted = 0
  AND EXISTS (SELECT 1 FROM ehr.ehr_regularize_apply a WHERE CAST(a.id AS CHAR) = i.biz_id);

SELECT 'visible' item, COUNT(*) n
FROM settings.appr_instance i
JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
WHERE i.biz_type = 'ehr.regularize'
  AND i.deleted = 0
  AND EXISTS (SELECT 1 FROM ehr.ehr_regularize_apply a WHERE CAST(a.id AS CHAR) = i.biz_id)
  AND (i.applicant_id = u.id
       OR EXISTS (SELECT 1 FROM settings.appr_task t
                  WHERE t.instance_id = i.id AND t.deleted = 0
                    AND (t.approver_id = u.id OR t.delegate_owner_id = u.id)));

SELECT CASE WHEN
  (SELECT COUNT(*) FROM settings.appr_instance i
   WHERE i.biz_type = 'ehr.regularize' AND i.deleted = 0
     AND EXISTS (SELECT 1 FROM ehr.ehr_regularize_apply a WHERE CAST(a.id AS CHAR) = i.biz_id))
  =
  (SELECT COUNT(*) FROM settings.appr_instance i
   JOIN sso_ms.sso_account u ON u.username = 'wanghaoran' AND u.deleted = 0
   WHERE i.biz_type = 'ehr.regularize' AND i.deleted = 0
     AND EXISTS (SELECT 1 FROM ehr.ehr_regularize_apply a WHERE CAST(a.id AS CHAR) = i.biz_id)
     AND (i.applicant_id = u.id
          OR EXISTS (SELECT 1 FROM settings.appr_task t
                     WHERE t.instance_id = i.id AND t.deleted = 0
                       AND (t.approver_id = u.id OR t.delegate_owner_id = u.id))))
  THEN 'PROD-OK' ELSE 'CHECK-FAIL' END AS result;
