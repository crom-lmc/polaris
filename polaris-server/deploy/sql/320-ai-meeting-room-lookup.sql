-- ============================================================================
-- 320: 会议室预定模板增加「字段自动补全配置」，AI 草稿按人数+时段自动匹配空闲会议室与日期
-- 幂等：可重复执行；不改业务库，仅通过 AI 服务只读查询 polaris_meetingroom
-- ============================================================================

USE `polaris_ai`;

SET @col_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'polaris_ai' AND TABLE_NAME = 'ai_doc_template' AND COLUMN_NAME = 'lookup_config');
SET @sql = IF(@col_exists = 0,
  'ALTER TABLE `ai_doc_template` ADD COLUMN `lookup_config` TEXT NULL COMMENT ''可选自动补全配置（如会议室空闲时段与容量匹配）'' AFTER `checks`',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE `ai_doc_template`
   SET `lookup_config` = '{"type":"MEETING_ROOM","roomField":"会议室","dateField":"日期","capacityField":"参会人数","startField":"开始时间","endField":"结束时间","roomTable":"polaris_meetingroom.meeting_room","bookingTable":"polaris_meetingroom.meeting_booking","maxScanDays":7}',
       `fields_schema` = '[{"label":"会议室","type":"text","fieldKey":"roomName","required":true,"note":"按参会人数与时段自动匹配空闲会议室，进入表单后可调整"},{"label":"日期","type":"date","fieldKey":"date","required":true},{"label":"开始时间","type":"time","fieldKey":"startTime","required":true},{"label":"结束时间","type":"time","fieldKey":"endTime","required":true},{"label":"会议主题","type":"text","fieldKey":"title","required":true},{"label":"参会人数","type":"number","fieldKey":"attendeeCount"},{"label":"备注","type":"textarea","fieldKey":"remark"}]',
       `updated_at` = NOW()
 WHERE `tpl_key` = 'meeting' AND `deleted` = 0;

SELECT tpl_key, lookup_config FROM `ai_doc_template` WHERE `tpl_key` = 'meeting' AND `deleted` = 0;
