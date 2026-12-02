-- ============================================================================
-- 144 - 服务台「提交工单 / 我的工单 / 工单详情」合并为一个菜单
--
-- 口径：
--   列表 / 新增 / 详情是同一业务功能，侧栏只保留「我的工单」一个一级菜单；
--   「提交工单」和「工单详情」降为按钮权限（type=2）挂到「我的工单」下，
--   前端通过列表页「＋ 新建工单」和工单号/详情按钮进入，不再单列菜单凑数。
--   权限码保持原样，不老人角色授权失效；仅调整 type / parent_id / sort / name。
-- 幂等：先备份再 UPDATE，可重复执行。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 144-service-ticket-menu-merge.sql
-- ============================================================================

USE sso_ms;

DROP TABLE IF EXISTS sso_ms.bak_144_sso_permission_ticket_menu;
CREATE TABLE sso_ms.bak_144_sso_permission_ticket_menu AS
SELECT `id`, `code`, `name`, `type`, `parent_id`, `sort`, `remark`, `updated_at`
  FROM `sso_ms`.`sso_permission`
 WHERE `app_code`='service' AND `deleted`=0
   AND `code` IN ('service:ticket:list','service:submit:create','service:detail:list',
                  'service:ticket:create','service:ticket:edit','service:ticket:submit',
                  'service:ticket:delete');

-- 菜单重排序：删掉「提交工单」「工单详情」两个一级菜单后不留空档。
UPDATE `sso_ms`.`sso_permission`
   SET `sort` = CASE `code`
       WHEN 'service:dashboard:view' THEN 0
       WHEN 'service:catalog:list' THEN 1
       WHEN 'service:ticket:list' THEN 2
       WHEN 'service:pool:list' THEN 3
       WHEN 'service:handle:list' THEN 4
       WHEN 'service:stats:list' THEN 5
       WHEN 'service:rule:list' THEN 6
       WHEN 'service:schedule:list' THEN 7
       WHEN 'service:satisfaction:list' THEN 8
       WHEN 'service:faq:list' THEN 9
       WHEN 'service:todo:list' THEN 10
   END, `updated_at` = NOW()
 WHERE `app_code`='service' AND `deleted`=0 AND `type`=1
   AND `code` IN ('service:dashboard:view','service:catalog:list','service:ticket:list',
                  'service:pool:list','service:handle:list','service:stats:list',
                  'service:rule:list','service:schedule:list','service:satisfaction:list',
                  'service:faq:list','service:todo:list');

-- 新增入口 / 详情入口降为按钮，挂到「我的工单」下；权限码保留，接口鉴权不变。
UPDATE `sso_ms`.`sso_permission` p
  JOIN `sso_ms`.`sso_permission` m
    ON m.`app_code`='service' AND m.`code`='service:ticket:list' AND m.`deleted`=0
   SET p.`type`=2, p.`parent_id`=m.`id`,
       p.`name`=CASE p.`code` WHEN 'service:submit:create' THEN '提交工单入口' ELSE '查看工单详情' END,
       p.`sort`=CASE p.`code` WHEN 'service:submit:create' THEN 1 ELSE 2 END,
       p.`remark`=CASE p.`code` WHEN 'service:submit:create' THEN '我的工单列表中的新建工单入口，不作为独立菜单'
                                ELSE '我的工单列表中的详情入口，不作为独立菜单' END,
       p.`updated_at`=NOW()
 WHERE p.`app_code`='service' AND p.`deleted`=0
   AND p.`code` IN ('service:submit:create','service:detail:list');

-- 「新建工单」按钮原来挂在提交工单菜单下，一并改挂我的工单。
UPDATE `sso_ms`.`sso_permission` p
  JOIN `sso_ms`.`sso_permission` m
    ON m.`app_code`='service' AND m.`code`='service:ticket:list' AND m.`deleted`=0
   SET p.`parent_id`=m.`id`, p.`sort`=3, p.`updated_at`=NOW()
 WHERE p.`app_code`='service' AND p.`deleted`=0 AND p.`code`='service:ticket:create';

-- 角色说明同步口径（角色权限关联不变）。
UPDATE `sso_ms`.`sso_role`
   SET `remark`='我的工单（列表/新增/详情聚合）与基础统计', `updated_at`=NOW()
 WHERE `code`='SERVICE_USER' AND `app_code`='service' AND `deleted`=0;

SELECT `code`, `name`, `type`, `parent_id`, `sort`
  FROM `sso_ms`.`sso_permission`
 WHERE `app_code`='service' AND `deleted`=0 AND `type`=1
 ORDER BY `sort`, `id`;

SELECT `code`, `name`, `type`, `parent_id`, `sort`
  FROM `sso_ms`.`sso_permission`
 WHERE `app_code`='service' AND `deleted`=0
   AND `code` IN ('service:submit:create','service:detail:list','service:ticket:create')
 ORDER BY `sort`, `id`;
