-- 恢复 HR 服务台「证明开具」入口。
-- 口径：HR-01 入离职、HR-03 薪资社保仍归人事中心；HR-02 证明开具由服务台继续受理。
-- 执行库：settings（106 MySQL 10.2.0.7）。幂等：仅按 value 改状态/排序，不新增记录。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

USE `settings`;

UPDATE `cfg_dict_item`
SET `status` = 1, `updated_at` = NOW()
WHERE `type_code` = 'service.category' AND `value` = 'HR' AND `deleted` = 0;

UPDATE `cfg_dict_item`
SET `status` = 1,
    `sort` = 1,
    `remark` = '{"category":"HR 服务","kind":"service"}',
    `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `value` = 'HR-02' AND `deleted` = 0;

SELECT `type_code`, `value`, `label`, `sort`, `status`
FROM `cfg_dict_item`
WHERE `type_code` IN ('service.category', 'service.item') AND `deleted` = 0
ORDER BY `type_code`, `sort`, `value`;
