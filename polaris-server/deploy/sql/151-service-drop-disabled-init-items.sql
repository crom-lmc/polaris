-- 服务台初始化收尾：初始化阶段不再保留停用事项，直接物理删除。
-- 说明：这是 service 域一次性初始化清理，不改变 settings 字典通用的「启用/停用」语义；
--       其它业务字典的停用项仍需保留，仅供历史数据回显。
-- 执行顺序：先 148（停用重叠项）→ 150（恢复 HR 证明开具）→ 本脚本。
-- 执行库：settings（106 MySQL 10.2.0.7）。幂等：删除前备份，重复执行无停用项时不再删除。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

USE `settings`;

CREATE TABLE IF NOT EXISTS `bak_151_service_dict_disabled` AS
SELECT *
FROM `cfg_dict_item`
WHERE `type_code` IN ('service.item', 'service.category')
  AND `status` = 0
  AND `deleted` = 0;

DELETE FROM `cfg_dict_item`
WHERE `type_code` = 'service.item'
  AND `status` = 0
  AND `deleted` = 0;

DELETE FROM `cfg_dict_item`
WHERE `type_code` = 'service.category'
  AND `status` = 0
  AND `deleted` = 0;

SELECT `type_code`, `value`, `label`, `sort`, `status`
FROM `cfg_dict_item`
WHERE `type_code` IN ('service.category', 'service.item') AND `deleted` = 0
ORDER BY `type_code`, `sort`, `value`;
