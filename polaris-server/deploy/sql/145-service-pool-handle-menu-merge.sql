-- ============================================================================
-- 145 - 服务台「工单池 / 接单处理」合并为一个菜单
--
-- 口径：
--   工单池是工单列表，接单处理是该列表内某张工单的处理详情视图，属于同一业务对象；
--   侧栏只保留「工单池」一个一级菜单，「接单处理」降为按钮权限（type=2）挂到工单池下。
--   前端通过工单池列表「处理」按钮进入 /handle 隐藏路由；权限码 service:handle:list 保留，
--   角色授权与接口鉴权均不变，仅调整 type / parent_id / sort / name / remark。
-- 幂等：先备份再 UPDATE，可重复执行。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 145-service-pool-handle-menu-merge.sql
-- ============================================================================

USE sso_ms;

DROP TABLE IF EXISTS sso_ms.bak_145_sso_permission_pool_menu;
CREATE TABLE sso_ms.bak_145_sso_permission_pool_menu AS
SELECT `id`, `code`, `name`, `type`, `parent_id`, `sort`, `remark`, `updated_at`
  FROM `sso_ms`.`sso_permission`
 WHERE `app_code`='service' AND `deleted`=0
   AND `code` IN ('service:pool:list','service:handle:list','service:ticket:claim',
                  'service:ticket:resolve','service:ticket:close');

-- 菜单重排序：删掉「接单处理」一级菜单后不留空档。
UPDATE `sso_ms`.`sso_permission`
   SET `sort` = CASE `code`
       WHEN 'service:dashboard:view' THEN 0
       WHEN 'service:catalog:list' THEN 1
       WHEN 'service:ticket:list' THEN 2
       WHEN 'service:pool:list' THEN 3
       WHEN 'service:stats:list' THEN 4
       WHEN 'service:rule:list' THEN 5
       WHEN 'service:schedule:list' THEN 6
       WHEN 'service:satisfaction:list' THEN 7
       WHEN 'service:faq:list' THEN 8
       WHEN 'service:todo:list' THEN 9
   END, `updated_at` = NOW()
 WHERE `app_code`='service' AND `deleted`=0 AND `type`=1
   AND `code` IN ('service:dashboard:view','service:catalog:list','service:ticket:list',
                  'service:pool:list','service:stats:list','service:rule:list',
                  'service:schedule:list','service:satisfaction:list','service:faq:list',
                  'service:todo:list');

-- 接单处理降为按钮，挂到「工单池」下；权限码保留，接口鉴权不变。
UPDATE `sso_ms`.`sso_permission` p
  JOIN `sso_ms`.`sso_permission` m
    ON m.`app_code`='service' AND m.`code`='service:pool:list' AND m.`deleted`=0
   SET p.`type`=2, p.`parent_id`=m.`id`,
       p.`name`='接单处理视图',
       p.`sort`=1,
       p.`remark`='工单池列表中的处理详情视图，不作为独立菜单',
       p.`updated_at`=NOW()
 WHERE p.`app_code`='service' AND p.`deleted`=0
   AND p.`code`='service:handle:list';

-- 认领 / 处理完成 / 关闭按钮统一挂到「工单池」下。
UPDATE `sso_ms`.`sso_permission` p
  JOIN `sso_ms`.`sso_permission` m
    ON m.`app_code`='service' AND m.`code`='service:pool:list' AND m.`deleted`=0
   SET p.`parent_id`=m.`id`,
       p.`sort`=CASE p.`code` WHEN 'service:ticket:claim' THEN 2
                              WHEN 'service:ticket:resolve' THEN 3
                              ELSE 4 END,
       p.`updated_at`=NOW()
 WHERE p.`app_code`='service' AND p.`deleted`=0
   AND p.`code` IN ('service:ticket:claim','service:ticket:resolve','service:ticket:close');

-- 角色说明同步口径（角色权限关联不变）。
UPDATE `sso_ms`.`sso_role`
   SET `remark`='服务台全量菜单与按钮（工单列表/处理视图聚合）', `updated_at`=NOW()
 WHERE `code`='SERVICE_ADMIN' AND `app_code`='service' AND `deleted`=0;

SELECT `code`, `name`, `type`, `parent_id`, `sort`
  FROM `sso_ms`.`sso_permission`
 WHERE `app_code`='service' AND `deleted`=0 AND `type`=1
 ORDER BY `sort`, `id`;

SELECT `code`, `name`, `type`, `parent_id`, `sort`, `remark`
  FROM `sso_ms`.`sso_permission`
 WHERE `app_code`='service' AND `deleted`=0
   AND `code` IN ('service:pool:list','service:handle:list','service:ticket:claim',
                  'service:ticket:resolve','service:ticket:close')
 ORDER BY `sort`, `id`;
