-- ============================================================================
-- 296 - 服务台 FAQ 知识接入 App：补齐自助用户的只读权限
--
-- 背景：FAQ 查询接口 /api/service/faqs 与「有帮助」反馈接口均要求
--       service:faq:list。141 初始化时该码只落到 SERVICE_ADMIN / SUPER_ADMIN，
--       普通申请人角色（EMPLOYEE_SELF / SERVICE_USER / SERVICE_AGENT）访问会 403。
--       App 工作台的「FAQ 知识」面向全员，故按与催办权限相同的范围补授权。
--
-- 幂等：INSERT IGNORE；不授予维护类 service:faq:edit。
-- 生效：account 服务重启刷新权限快照后，新令牌下发；已登录用户重新登录或等令牌刷新。
-- 执行方式（MySQL 5.7，utf8mb4）：
--   mysql --default-character-set=utf8mb4 -uroot -p < 296-service-faq-app-read-permission.sql
-- ============================================================================

USE `sso_ms`;

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`, `permission_id`)
SELECT r.`id`, p.`id`
  FROM `sso_ms`.`sso_role` r
  JOIN `sso_ms`.`sso_permission` p
    ON p.`app_code`='service' AND p.`code`='service:faq:list' AND p.`deleted`=0
 WHERE r.`deleted`=0
   AND r.`code` IN ('EMPLOYEE_SELF','SERVICE_USER','SERVICE_AGENT','SERVICE_ADMIN','SUPER_ADMIN');
