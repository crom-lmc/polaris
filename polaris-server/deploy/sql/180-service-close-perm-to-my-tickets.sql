-- ============================================================================
-- 180 - 服务台「关闭工单」按钮权限从「工单池」改挂到「我的工单」
--
-- 口径：
--   service:ticket:close 对应的是「我的工单」页里申请人的「确认完成 / 打回」按钮
--   （后端 /api/service/tickets/{id}/close 与 /reopen 均 @Permit(SERVICE_TICKET_CLOSE)），
--   满意度评价接口亦复用此码；此前 SQL145 误将其与认领/处理完成一起归到「工单池」下。
--   本次仅调整权限树展示归类（parent_id / sort / remark），权限码本身不变，
--   角色授权关联（sso_role_permission）与接口鉴权均不受影响。
-- 幂等：先备份再 UPDATE，可重复执行。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 180-service-close-perm-to-my-tickets.sql
-- ============================================================================

USE sso_ms;

DROP TABLE IF EXISTS sso_ms.bak_180_service_close_perm;
CREATE TABLE sso_ms.bak_180_service_close_perm AS
SELECT `id`, `code`, `name`, `type`, `parent_id`, `sort`, `remark`, `updated_at`
  FROM `sso_ms`.`sso_permission`
 WHERE `app_code`='service' AND `deleted`=0
   AND `code`='service:ticket:close';

-- 改挂到「我的工单」(service:ticket:list) 下，排在删除工单之后。
UPDATE `sso_ms`.`sso_permission` p
  JOIN `sso_ms`.`sso_permission` m
    ON m.`app_code`='service' AND m.`code`='service:ticket:list' AND m.`deleted`=0
   SET p.`parent_id`=m.`id`,
       p.`sort`=4,
       p.`remark`='我的工单申请人确认完成/打回按钮（接口鉴权不变）',
       p.`updated_at`=NOW()
 WHERE p.`app_code`='service' AND p.`deleted`=0
   AND p.`code`='service:ticket:close';

-- 验证：应看到 close 的 parent_code = service:ticket:list
SELECT c.`code`, c.`name`, c.`type`, c.`parent_id`, m.`code` AS parent_code, c.`sort`, c.`remark`
  FROM `sso_ms`.`sso_permission` c
  LEFT JOIN `sso_ms`.`sso_permission` m ON m.`id`=c.`parent_id`
 WHERE c.`app_code`='service' AND c.`deleted`=0
   AND c.`code` IN ('service:ticket:list','service:pool:list','service:ticket:close')
 ORDER BY c.`code`;
