-- ============================================================================
-- 187 - 服务台统一待办改读配置中心的「工单待处理提醒」
--
-- 背景：
--   settings.cfg_notice_rule 的 service.ticket.assigned（工单待处理提醒）
--   原 channel=2（Web 消息），派单后写入 notice_message.kind=2，
--   而统一待办只认 kind=1（Web 待办），所以页面统计/列表/来源分布全是 0。
--
-- 口径（用户定稿）：
--   1. 统一待办读取配置中心「工单待处理提醒」规则生成的待办；
--   2. 点击待办直接跳到工单处理/详情页面；
--   3. 单据处理完成时，该工单待办由后端统一置读。
--
-- 本脚本只做两件事：
--   1. 把规则 channel 从 2 改为 1（后续派单生成 Web 待办）；
--   2. 把存量同源消息 kind 从 2 改为 1（已有数据立即出现在统一待办）。
-- 已读/未读保持不变：未读=待处理，已读=已完成。
--
-- 幂等：备份表仅建一次且补插不覆盖；UPDATE 均带 <> 条件，重跑无副作用。
-- 执行：mysql --default-character-set=utf8mb4 -uroot -p < 187-service-todo-from-notice.sql
-- ============================================================================

CREATE TABLE IF NOT EXISTS `settings`.`bak_187_cfg_notice_rule_assigned` AS
SELECT * FROM `settings`.`cfg_notice_rule` WHERE `code` = 'service.ticket.assigned';

INSERT INTO `settings`.`bak_187_cfg_notice_rule_assigned`
SELECT r.* FROM `settings`.`cfg_notice_rule` r
WHERE r.`code` = 'service.ticket.assigned'
  AND NOT EXISTS (
    SELECT 1 FROM `settings`.`bak_187_cfg_notice_rule_assigned` b WHERE b.`id` = r.`id`
  );

CREATE TABLE IF NOT EXISTS `settings`.`bak_187_notice_message_assigned` AS
SELECT * FROM `settings`.`notice_message` WHERE `rule_code` = 'service.ticket.assigned';

INSERT INTO `settings`.`bak_187_notice_message_assigned`
SELECT m.* FROM `settings`.`notice_message` m
WHERE m.`rule_code` = 'service.ticket.assigned'
  AND NOT EXISTS (
    SELECT 1 FROM `settings`.`bak_187_notice_message_assigned` b WHERE b.`id` = m.`id`
  );

UPDATE `settings`.`cfg_notice_rule`
   SET `channel` = 1, `updated_at` = NOW()
 WHERE `code` = 'service.ticket.assigned'
   AND `deleted` = 0
   AND `channel` <> 1;

UPDATE `settings`.`notice_message`
   SET `kind` = 1, `updated_at` = NOW()
 WHERE `rule_code` = 'service.ticket.assigned'
   AND `deleted` = 0
   AND `kind` <> 1;

-- ---------- 验证 ----------
SELECT '--- 规则渠道（channel=1 表示 Web 待办）---' AS result;
SELECT `id`, `code`, `name`, `channel`, `enabled`
  FROM `settings`.`cfg_notice_rule`
 WHERE `code` = 'service.ticket.assigned' AND `deleted` = 0;

SELECT '--- 存量待办按读状态分布 ---' AS result;
SELECT `kind`,
       IF(`read_at` IS NULL, '待处理', '已完成') AS todo_status,
       COUNT(*) AS cnt
  FROM `settings`.`notice_message`
 WHERE `rule_code` = 'service.ticket.assigned' AND `deleted` = 0
 GROUP BY `kind`, IF(`read_at` IS NULL, '待处理', '已完成');
