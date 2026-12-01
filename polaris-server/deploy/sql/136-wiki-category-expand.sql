-- 知识分类扩展：在「通用知识/制度规范/技术文档」基础上按文档类型新增 8 类
-- 分类值由 settings 字典 wiki.article.category 下发，前端兜底保持同口径
-- 幂等：INSERT IGNORE；id 1510011 起（1510001-1510010 已占用）
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510011,'wiki.article.category','PRODUCT','产品资料',4,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510012,'wiki.article.category','MANUAL','操作手册',5,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510013,'wiki.article.category','PROCESS','业务流程',6,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510014,'wiki.article.category','PROJECT','项目文档',7,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510015,'wiki.article.category','TRAINING','培训资料',8,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510016,'wiki.article.category','MEETING','会议纪要',9,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510017,'wiki.article.category','FAQ','常见问题',10,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510018,'wiki.article.category','CASE','案例复盘',11,1,'',1,0,NOW(),NOW());
