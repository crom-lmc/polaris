-- ============================================================================
-- 185 - 服务台 SLA 阈值配置：全局默认 + 分类 + 事项三级
--
-- 背景：工作台「SLA 达标率」一直是写死的「—」（设计稿占位），后端无字段、
--       无阈值来源。本次在 settings 建 cfg_sla_threshold 单表做表格化配置，
--       全局默认必填（禁删禁停用），分类/事项按需覆盖，优先级 事项>分类>全局。
--
-- 幂等：建表 IF NOT EXISTS；种子 INSERT IGNORE；权限码/授权 INSERT IGNORE。
-- 执行库：settings（配置表+种子）、sso_ms（权限码+角色授权）。
-- 生效：需重启 106 settings（内部接口+种子）、209 service（Feign 读配置）。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 185-sla-threshold-config.sql
-- ============================================================================

USE settings;

CREATE TABLE IF NOT EXISTS `cfg_sla_threshold` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `scope` varchar(16) NOT NULL COMMENT '作用域：GLOBAL全局默认 CATEGORY分类 ITEM事项',
  `target_code` varchar(64) NOT NULL DEFAULT '' COMMENT 'GLOBAL为空；CATEGORY=IT/AD/HR；ITEM=事项编码如IT-04',
  `target_name` varchar(128) NOT NULL DEFAULT '' COMMENT '展示名',
  `sla_hours` int(11) NOT NULL COMMENT 'SLA阈值小时，首次响应不超过即达标',
  `enabled` tinyint(4) NOT NULL DEFAULT '1' COMMENT '1启用 0停用',
  `built_in` tinyint(4) NOT NULL DEFAULT '0' COMMENT '1内置（全局默认行，禁删禁停用）',
  `sort` int(11) NOT NULL DEFAULT '0',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sla_threshold_target` (`scope`,`target_code`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务台SLA阈值配置';

-- 全局默认兜底行（必填，24 小时，与既有埋点 service.sla.hours 一致）
INSERT IGNORE INTO `cfg_sla_threshold`
  (`id`,`scope`,`target_code`,`target_name`,`sla_hours`,`enabled`,`built_in`,`sort`,`deleted`,`created_at`,`updated_at`)
VALUES (2026120400000001901,'GLOBAL','','全局默认',24,1,1,0,0,NOW(),NOW());

-- ---------- 权限码：settings 应用的菜单 + 查看 + 管理 ----------
USE sso_ms;

INSERT IGNORE INTO `sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES
  (2026120400000001901,'sla','SLA 阈值配置',1,0,8,'服务台 SLA 阈值：全局默认/分类/事项',NOW(),NOW(),0,'settings'),
  (2026120400000001902,'sla:view','查看 SLA 阈值',2,2026120400000001901,1,'',NOW(),NOW(),0,'settings'),
  (2026120400000001903,'sla:manage','编辑 SLA 阈值',2,2026120400000001901,2,'',NOW(),NOW(),0,'settings');

-- 授权给超管与运维（SUPER_ADMIN / OPS_ADMIN / OPS_READONLY 只读）
INSERT IGNORE INTO `sso_role_permission` (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM `sso_ms`.`sso_role` r
  JOIN `sso_ms`.`sso_permission` p
    ON p.`app_code`='settings' AND p.`code` IN ('sla:view','sla:manage') AND p.`deleted`=0
 WHERE r.`deleted`=0 AND r.`code` IN ('SUPER_ADMIN','OPS_ADMIN');

INSERT IGNORE INTO `sso_role_permission` (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM `sso_ms`.`sso_role` r
  JOIN `sso_ms`.`sso_permission` p
    ON p.`app_code`='settings' AND p.`code`='sla:view' AND p.`deleted`=0
 WHERE r.`deleted`=0 AND r.`code`='OPS_READONLY';

-- ---------- 验证 ----------
SELECT '--- SLA 阈值配置 ---' AS result;
SELECT `scope`,`target_code`,`target_name`,`sla_hours`,`enabled`,`built_in` FROM settings.`cfg_sla_threshold` WHERE `deleted`=0 ORDER BY `scope`,`sort`;
SELECT '--- SLA 权限码 ---' AS result;
SELECT `code`,`name`,`app_code` FROM sso_ms.`sso_permission` WHERE `code` IN ('sla','sla:view','sla:manage') AND `deleted`=0;
