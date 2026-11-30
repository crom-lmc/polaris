-- 126-approve-cms-pending-articles.sql
-- 用途：把 120 号造数脚本里的 25 篇「审批中」文章改为「审批通过」，并补齐完整审批流。
-- 口径（严格对齐 120 号脚本中已通过的模板）：
--   文章     status 6 -> 3，published_at = 审批完成 +2h，audit_at = 审批完成，
--            audit_note = '审批通过并已发布'，auditor_name = '审批中心'
--   审批实例 status 0 -> 1，current_step -> 2，finished_at = created_at + 24h
--   审批任务 status 0 -> 1，意见/时间按模板：内容审核通过(+8h)、终审通过(+24h)
--   审批动作 补 50 条 APPROVE（每单 2 条），ID 段 9002000000000000326~0375
-- 范围：仅 120 号脚本 ID 段（article 3000…001~0125 / instance 9000…001~0125）且当前仍审批中的数据，
--       幂等可重跑；不影响真实业务单据与其它审批单。
-- MySQL 5.7：不使用 ROW_NUMBER / CTE，审批动作 ID 用会话变量递增。

SET NAMES utf8mb4;

-- 备份（IF NOT EXISTS 保证重跑不覆盖首次备份）
CREATE TABLE IF NOT EXISTS cms.bak_126_article       AS SELECT * FROM cms.cms_article;
CREATE TABLE IF NOT EXISTS settings.bak_126_appr_instance AS SELECT * FROM settings.appr_instance;
CREATE TABLE IF NOT EXISTS settings.bak_126_appr_task     AS SELECT * FROM settings.appr_task;
CREATE TABLE IF NOT EXISTS settings.bak_126_appr_action   AS SELECT * FROM settings.appr_action;

START TRANSACTION;

-- 1) 审批任务：两级任务置为已通过，补意见与审批时间
UPDATE settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id
SET t.status = 1,
    t.opinion = CASE t.step_seq WHEN 1 THEN '内容审核通过' ELSE '终审通过' END,
    t.acted_at = DATE_ADD(i.created_at, INTERVAL IF(t.step_seq = 1, 8, 24) HOUR),
    t.updated_at = DATE_ADD(i.created_at, INTERVAL IF(t.step_seq = 1, 8, 24) HOUR)
WHERE i.biz_type = 'cms.article_publish'
  AND i.id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND MOD(i.id, 5) = 0
  AND i.status = 0
  AND t.deleted = 0
  AND t.status = 0;

-- 2) 补审批动作轨迹：每单 2 条 APPROVE，NOT EXISTS 保证幂等
SET @rn = 0;
INSERT INTO settings.appr_action
    (id, instance_id, task_id, step_seq, node_id, node_name,
     actor_id, actor_name, action, target_id, target_name, opinion,
     deleted, created_at, updated_at)
SELECT 9002000000000000325 + (@rn := @rn + 1),
       t.instance_id, t.id, t.step_seq, t.node_id, t.node_name,
       t.approver_id, t.approver_name, 'APPROVE', NULL, '', t.opinion,
       0, t.acted_at, t.acted_at
FROM settings.appr_task t
JOIN settings.appr_instance i ON i.id = t.instance_id
WHERE i.biz_type = 'cms.article_publish'
  AND i.id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND MOD(i.id, 5) = 0
  AND t.deleted = 0
  AND t.status = 1
  AND NOT EXISTS (
      SELECT 1 FROM settings.appr_action a
      WHERE a.task_id = t.id AND a.action = 'APPROVE'
  )
ORDER BY t.instance_id, t.step_seq;

-- 3) 审批实例：审批中 -> 已通过，补完成时间
UPDATE settings.appr_instance i
SET i.status = 1,
    i.current_step = i.total_step,
    i.finished_at = DATE_ADD(i.created_at, INTERVAL 24 HOUR),
    i.updated_at = DATE_ADD(i.created_at, INTERVAL 24 HOUR)
WHERE i.biz_type = 'cms.article_publish'
  AND i.id BETWEEN 9000000000000000001 AND 9000000000000000125
  AND MOD(i.id, 5) = 0
  AND i.status = 0;

-- 4) 文章：审批中 -> 已发布，补发布/审计字段
UPDATE cms.cms_article a
JOIN settings.appr_instance i ON i.id = a.approval_instance_id
SET a.status = 3,
    a.published_at = DATE_ADD(i.created_at, INTERVAL 26 HOUR),
    a.audit_at = DATE_ADD(i.created_at, INTERVAL 24 HOUR),
    a.audit_note = '审批通过并已发布',
    a.auditor_name = '审批中心'
WHERE a.deleted = 0
  AND a.status = 6
  AND a.id BETWEEN 3000000000000000001 AND 3000000000000000125
  AND i.biz_type = 'cms.article_publish'
  AND i.status = 1;

-- 校验（在事务内，试跑替换为 ROLLBACK 时可见真实结果）
SELECT 'article_status' AS chk, status, COUNT(*) AS c
FROM cms.cms_article WHERE deleted = 0 AND id BETWEEN 3000000000000000001 AND 3000000000000000125 GROUP BY status;
SELECT 'appr_status' AS chk, status, COUNT(*) AS c
FROM settings.appr_instance WHERE biz_type = 'cms.article_publish' AND id BETWEEN 9000000000000000001 AND 9000000000000000125 GROUP BY status;
SELECT 'task_pending' AS chk, COUNT(*) AS c
FROM settings.appr_task t JOIN settings.appr_instance i ON i.id = t.instance_id
WHERE i.biz_type = 'cms.article_publish' AND i.id BETWEEN 9000000000000000001 AND 9000000000000000125 AND t.status = 0 AND t.deleted = 0;
SELECT 'approve_action' AS chk, COUNT(*) AS c
FROM settings.appr_action a JOIN settings.appr_instance i ON i.id = a.instance_id
WHERE i.biz_type = 'cms.article_publish' AND i.id BETWEEN 9000000000000000001 AND 9000000000000000125 AND a.action = 'APPROVE' AND a.deleted = 0;
SELECT 'article_pending' AS chk, COUNT(*) AS c FROM cms.cms_article WHERE deleted = 0 AND status = 6;
SELECT 'result' AS chk, CASE WHEN
    (SELECT COUNT(*) FROM cms.cms_article WHERE deleted=0 AND status=6) = 0
    AND (SELECT COUNT(*) FROM settings.appr_instance WHERE biz_type='cms.article_publish' AND id BETWEEN 9000000000000000001 AND 9000000000000000125 AND status=0) = 0
    AND (SELECT COUNT(*) FROM settings.appr_action a JOIN settings.appr_instance i ON i.id=a.instance_id WHERE i.biz_type='cms.article_publish' AND i.id BETWEEN 9000000000000000001 AND 9000000000000000125 AND a.action='APPROVE' AND a.deleted=0) = 250
    THEN 'PROD-OK' ELSE 'CHECK-FAIL' END AS v;

COMMIT;
