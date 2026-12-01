-- 工作月报 / 年度述职报告从「通用知识」拆分为独立分类
-- 分类值由 settings 字典 wiki.article.category 下发，前端兜底保持同口径
-- 幂等：INSERT IGNORE + UPDATE 按 template_name 限定；id 1510019/1510020 空闲（1510011-1510018 已占用）
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510019,'wiki.article.category','REPORT','工作汇报',12,1,'月报等周期性工作汇报',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510020,'wiki.article.category','ANNUAL_REPORT','述职报告',13,1,'年度述职报告',1,0,NOW(),NOW());

-- 模板分类
UPDATE `polaris_wiki`.`wiki_template` SET `category`='REPORT', `updated_at`=NOW() WHERE `id`=30012 AND `deleted`=0;
UPDATE `polaris_wiki`.`wiki_template` SET `category`='ANNUAL_REPORT', `updated_at`=NOW() WHERE `id`=30013 AND `deleted`=0;

-- 文章分类：严格按 template_name 限定，避免误伤同分类的普通公共知识
UPDATE `polaris_wiki`.`wiki_article` SET `category`='REPORT', `updated_at`=NOW() WHERE `deleted`=0 AND `template_name`='工作月报模板' AND `category`<>'REPORT';
UPDATE `polaris_wiki`.`wiki_article` SET `category`='ANNUAL_REPORT', `updated_at`=NOW() WHERE `deleted`=0 AND `template_name`='年度述职报告模板' AND `category`<>'ANNUAL_REPORT';
