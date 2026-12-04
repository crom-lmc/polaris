-- ============================================================================
-- 183 - 服务台修复：催办独立权限码 + 派单/催办通知规则接收人补配
--
-- 背景（本次服务台闭环审查发现的两个真实断点）：
--   1) 催办接口 /api/service/tickets/{id}/urge 原 @Permit(CLAIM, RESOLVE)，
--      申请人角色持有的是 close/list，点催办必 403。代码已改为独立码
--      service:ticket:urge（PermissionCodes + PermissionConstants 四处落地），
--      本脚本负责把该权限码落到 sso_permission 并按角色授权。
--   2) 线上 cfg_notice_rule 5 条服务台规则 receiver_account_ids 全为空，
--      ServiceNoticeSupport.receivers() 解析到空集 → 派单/打回/催办通知从不发出；
--      且缺 service.ticket.urged 规则码。本脚本补配 12 名服务台坐席为接收人，
--      并新增催办规则。
--
-- 幂等：权限码/角色授权/规则均用 INSERT IGNORE；接收人用条件 UPDATE（仅空值补配）。
-- 生效：需重启 account（106 权限快照）与 service（209 通知链路）。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 183-service-urge-perm-and-notice.sql
-- ============================================================================

-- ---------- 1. 催办权限码 ----------
USE sso_ms;

INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`, `app_code`, `code`, `name`, `type`, `parent_id`, `sort`, `remark`, `created_at`, `updated_at`, `deleted`)
SELECT 2026120200000003033, 'service', 'service:ticket:urge', '催办工单', 2, m.`id`, 5,
       '我的工单申请人催办按钮（催办接口独立鉴权）', NOW(), NOW(), 0
  FROM `sso_ms`.`sso_permission` m
 WHERE m.`app_code`='service' AND m.`code`='service:ticket:list' AND m.`deleted`=0
   AND NOT EXISTS (SELECT 1 FROM `sso_ms`.`sso_permission` p WHERE p.`code`='service:ticket:urge' AND p.`deleted`=0);

-- 授权范围：申请人（EMPLOYEE_SELF / SERVICE_USER）、坐席（SERVICE_AGENT）、
--           管理员（SERVICE_ADMIN）与超管。催办接口本身仍校验「发起人/处理人」身份。
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM `sso_ms`.`sso_role` r
  JOIN `sso_ms`.`sso_permission` p
    ON p.`app_code`='service' AND p.`code`='service:ticket:urge' AND p.`deleted`=0
 WHERE r.`deleted`=0
   AND r.`code` IN ('EMPLOYEE_SELF','SERVICE_USER','SERVICE_AGENT','SERVICE_ADMIN','SUPER_ADMIN');

-- ---------- 2. 通知规则接收人 ----------
USE settings;

-- 12 名服务台坐席账号 ID（固定段，与 SQL175 一致）
SET @svc_agents = '7100000000000000001,7100000000000000002,7100000000000000003,7100000000000000004,7100000000000000005,7100000000000000006,7100000000000000007,7100000000000000008,7100000000000000009,7100000000000000010,7100000000000000011,7100000000000000012';

-- 派单提醒（assigned）与打回/催办（urged）都发给全体坐席；仅当接收人为空时补配，不覆盖人工配置。
UPDATE `settings`.`cfg_notice_rule`
   SET `receiver_account_ids`=@svc_agents, `updated_at`=NOW()
 WHERE `code` IN ('service.ticket.assigned','service.ticket.urged')
   AND (`receiver_account_ids` IS NULL OR `receiver_account_ids`='');

-- 新增催办规则码（代码里 sendBatchByRule("service.ticket.urged") 依赖它）。
INSERT IGNORE INTO `settings`.`cfg_notice_rule`
  (`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`)
VALUES
  (11426,'service.ticket.urged','service','服务台','工单催办提醒','工单催办：{title}',
   '申请人催办工单「{title}」（{no}），请及时处理。详情：{link}',2,0,1,1,6,@svc_agents,'',0,NOW(),NOW());

-- ---------- 验证 ----------
SELECT '--- 催办权限码与授权角色 ---' AS result;
SELECT p.`code`, p.`name`, GROUP_CONCAT(r.`code` ORDER BY r.`code`) AS roles
  FROM sso_ms.`sso_permission` p
  LEFT JOIN sso_ms.`sso_role_permission` rp ON rp.`permission_id`=p.`id`
  LEFT JOIN sso_ms.`sso_role` r ON r.`id`=rp.`role_id` AND r.`deleted`=0
 WHERE p.`code`='service:ticket:urge' AND p.`deleted`=0
 GROUP BY p.`code`, p.`name`;

SELECT '--- 派单/催办规则接收人 ---' AS result;
SELECT `id`,`code`,`name`,`enabled`,`receiver_account_ids` FROM settings.`cfg_notice_rule`
 WHERE `code` IN ('service.ticket.assigned','service.ticket.urged') AND `deleted`=0
 ORDER BY `code`;
