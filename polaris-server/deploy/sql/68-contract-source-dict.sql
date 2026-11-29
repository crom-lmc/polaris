-- 68-contract-source-dict.sql
-- 合同来源字典：审批详情值域翻译（contract_source DIRECT/FROM_PLAN 显示中文）
-- 业务点配置：contract_source 数据类型选「字典」、值来源绑 contract.contract_source
-- 幂等：INSERT IGNORE，重复执行无副作用

INSERT IGNORE INTO `settings`.`cfg_dict_type`
  (`id`, `code`, `name`, `app_code`, `remark`, `built_in`, `status`, `deleted`, `created_at`, `updated_at`)
VALUES
  (11520, 'contract.contract_source', '合同来源', 'contract', '', 1, 1, 0, NOW(), NOW());

INSERT IGNORE INTO `settings`.`cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
VALUES
  (1500944, 'contract.contract_source', 'DIRECT', '直接新建', 1, 1, '', 1, 0, NOW(), NOW()),
  (1500945, 'contract.contract_source', 'FROM_PLAN', '计划转入', 2, 1, '', 1, 0, NOW(), NOW());
