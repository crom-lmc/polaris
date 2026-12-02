-- 删除三个行政服务事项：用印申请(AD-11)、访客接待申请(AD-12)、名片印制申请(AD-13)。
-- 口径：用户截图反馈这三个事项不要了，直接删除；svc_ticket / svc_assignment_rule 均无引用（已核对）。
-- 执行库：settings（106 MySQL 10.2.0.7）。幂等：删除前备份，重复执行无匹配行时不再删除。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

USE `settings`;

CREATE TABLE IF NOT EXISTS `bak_153_service_drop_items` AS
SELECT `id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `updated_at`
FROM `cfg_dict_item`
WHERE `type_code` = 'service.item'
  AND `value` IN ('AD-11', 'AD-12', 'AD-13');

DELETE FROM `cfg_dict_item`
WHERE `type_code` = 'service.item'
  AND `value` IN ('AD-11', 'AD-12', 'AD-13');

SELECT `value`, `label`
FROM `cfg_dict_item`
WHERE `type_code` = 'service.item' AND `deleted` = 0 AND `status` = 1
ORDER BY `value`;
