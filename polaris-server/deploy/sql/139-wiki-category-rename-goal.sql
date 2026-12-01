-- 分类标签改名 + 新增绩效目标
-- 1) REPORT 工作汇报 -> 月度报告；ANNUAL_REPORT 述职报告 -> 年度报告（只改 label，不动 value，历史数据分类值不变）
-- 2) 新增 GOAL 绩效目标（id 1510021，sort 14），用于上半年/下半年绩效目标
-- 幂等：UPDATE 带旧 label 条件；INSERT IGNORE 固定 id
UPDATE `settings`.`cfg_dict_item`
   SET `label`='月度报告', `remark`='月报等周期性月度报告', `updated_at`=NOW()
 WHERE `id`=1510019 AND `type_code`='wiki.article.category' AND `value`='REPORT' AND `deleted`=0;

UPDATE `settings`.`cfg_dict_item`
   SET `label`='年度报告', `remark`='年度述职报告', `updated_at`=NOW()
 WHERE `id`=1510020 AND `type_code`='wiki.article.category' AND `value`='ANNUAL_REPORT' AND `deleted`=0;

INSERT IGNORE INTO `settings`.`cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
VALUES (1510021, 'wiki.article.category', 'GOAL', '绩效目标', 14, 1, '上半年/下半年绩效目标', 1, 0, NOW(), NOW());
