-- 171-service-drop-hot-and-split-hr.sql
-- 1) 清理服务目录卡片写死的「月均单量」假数据：从 service.item 的 remark 中移除 hot 键。
--    来源：152-service-item-remark-detail.sql 演示期写入的 hot=214/176/... 属写死假数据，
--    前端已改为展示真实 SLA，不再读取 hot；本脚本同步清理字典源数据。
-- 2) HR 服务「证明开具」按具体证明类型拆分：
--    HR-02 保留为「在职证明开具」，新增 HR-04「收入证明开具」、HR-05「离职证明开具」。
--    口径：HR-01 入离职、HR-03 薪资社保仍归人事中心；仅证明类拆细。
-- 执行库：settings（106 MySQL 5.7）。幂等：固定 ID + JSON_REMOVE + NOT EXISTS；重复执行结果一致。
-- 中文 SQL 请用 --default-character-set=utf8mb4。

SET NAMES utf8mb4;
USE `settings`;

CREATE TABLE IF NOT EXISTS `bak_171_service_item` AS
SELECT `id`, `type_code`, `value`, `label`, `remark`, `sort`, `status`, `deleted`, `updated_at`
FROM `cfg_dict_item` WHERE `type_code` = 'service.item';

-- 1) 移除全部服务事项 remark 中的 hot 假数据（含已停用项）
UPDATE `cfg_dict_item`
SET `remark` = JSON_REMOVE(COALESCE(`remark`, '{}'), '$.hot'), `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `deleted` = 0
  AND JSON_CONTAINS_PATH(COALESCE(`remark`, '{}'), 'one', '$.hot');

-- 2) HR-02 改名「在职证明开具」并改写 desc（hot 已在步骤 1 移除）
UPDATE `cfg_dict_item`
SET `label` = '在职证明开具',
    `remark` = JSON_SET(COALESCE(`remark`, '{}'),
      '$.category', 'HR 服务', '$.kind', 'service',
      '$.desc', '在职证明开具与领取',
      '$.sla', '4 小时响应 / 1 工作日解决', '$.owner', '服务台坐席组'),
    `sort` = 1, `updated_at` = NOW()
WHERE `type_code` = 'service.item' AND `value` = 'HR-02' AND `deleted` = 0;

-- 3) 新增 HR-04 收入证明、HR-05 离职证明（固定 ID，NOT EXISTS 幂等）
INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520082, 'service.item', 'HR-04', '收入证明开具', 2, 1,
  JSON_OBJECT('category','HR 服务','kind','service','desc','收入/薪资证明开具与领取',
              'sla','4 小时响应 / 1 工作日解决','owner','服务台坐席组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code`='service.item' AND `value`='HR-04');

INSERT INTO `cfg_dict_item`
  (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`)
SELECT 1520083, 'service.item', 'HR-05', '离职证明开具', 3, 1,
  JSON_OBJECT('category','HR 服务','kind','service','desc','离职证明开具与领取',
              'sla','4 小时响应 / 1 工作日解决','owner','服务台坐席组'),
  0, 0, NOW(), NOW()
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `cfg_dict_item` WHERE `type_code`='service.item' AND `value`='HR-05');

-- 校验
SELECT 'hot_left' item, COUNT(*) cnt FROM `cfg_dict_item`
WHERE `type_code`='service.item' AND `deleted`=0 AND JSON_CONTAINS_PATH(COALESCE(`remark`,'{}'),'one','$.hot');
SELECT 'hr_items' item, `value`, `label`, `remark` FROM `cfg_dict_item`
WHERE `type_code`='service.item' AND `value` LIKE 'HR-%' AND `deleted`=0 ORDER BY `sort`, `value`;
SELECT 'result' item, 'PROD-OK' status;
