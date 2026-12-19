-- 312-approval-delegate-and-opinion.sql
-- 审批转签配置 + 常用审批意见配置。
--
-- 1) 转签（委托）：复用已有 appr_delegate 表，新增 app_code 列支持「应用维度」。
--    匹配优先级：具体 bizType > 应用 appCode > 全局（都空）；保存期校验同维度时段不重叠。
-- 2) 常用审批意见：新建 cfg_approval_opinion 表，按 APPROVE/REJECT 分组，可按应用隔离。
-- 3) 权限树：settings 配置中心新增「转签配置」「常用意见」两个菜单，
--    常用意见下挂「通过意见/驳回意见」两个页签，各菜单下挂管理按钮。
--    全部授权给员工自助角色与超管（用户 2026-12-20 要求）。
-- 幂等：列/表/权限/授权均按 information_schema 或 code 判重；执行前备份权限表。

-- ============================ 0. 备份权限树 ============================
CREATE TABLE IF NOT EXISTS sso_ms.bak_312_sso_permission LIKE sso_ms.sso_permission;
INSERT IGNORE INTO sso_ms.bak_312_sso_permission
  SELECT * FROM sso_ms.sso_permission
  WHERE code IN (
    'approval:delegate:view','approval:delegate:manage',
    'approval:opinion:view','approval:opinion:manage',
    'approval:opinion:approve-tab','approval:opinion:reject-tab');

-- ============================ 1. appr_delegate 加 app_code ============================
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'settings' AND TABLE_NAME = 'appr_delegate' AND COLUMN_NAME = 'app_code'
);
SET @sql_add = IF(@col_exists = 0,
  'ALTER TABLE settings.appr_delegate ADD COLUMN `app_code` VARCHAR(64) DEFAULT NULL COMMENT ''应用维度（appCode），空=全部应用；匹配优先级 具体类型>应用>全局'' AFTER `delegate_name`',
  'SELECT 1');
PREPARE stmt_add FROM @sql_add;
EXECUTE stmt_add;
DEALLOCATE PREPARE stmt_add;

-- ============================ 2. 常用审批意见表 ============================
CREATE TABLE IF NOT EXISTS settings.cfg_approval_opinion (
  `id`          bigint(20)   NOT NULL COMMENT '雪花ID',
  `group_type`  varchar(16)  NOT NULL COMMENT '分组：APPROVE通过 / REJECT驳回',
  `app_code`    varchar(64)  DEFAULT NULL COMMENT '归属应用，空=全局通用',
  `content`     varchar(500) NOT NULL COMMENT '意见内容',
  `sort`        int(11)      DEFAULT 0 COMMENT '排序，小的在前',
  `enabled`     tinyint(4)   DEFAULT 1 COMMENT '1启用/0停用',
  `deleted`     tinyint(4)   DEFAULT 0,
  `created_at`  datetime     DEFAULT CURRENT_TIMESTAMP,
  `updated_at`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_group_app` (`group_type`,`app_code`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='常用审批意见';

-- ============================ 3. 权限树 ============================
-- 父节点「审批配置」= 202612090000000112 (code=approval)
INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612200000000001, 'approval:delegate:view', '转签配置', 1, 202612090000000112, 13,
       '配置审批转签（委托）规则', NOW(), NOW(), 0, 'settings'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code='approval:delegate:view');

INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612200000000002, 'approval:delegate:manage', '管理转签', 2, 202612200000000001, 0,
       '新增/编辑/删除转签配置', NOW(), NOW(), 0, 'settings'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code='approval:delegate:manage');

INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612200000000003, 'approval:opinion:view', '常用意见', 1, 202612090000000112, 14,
       '配置常用审批意见', NOW(), NOW(), 0, 'settings'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code='approval:opinion:view');

INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612200000000004, 'approval:opinion:approve-tab', '通过意见', 3, 202612200000000003, 0,
       '通过分组页签', NOW(), NOW(), 0, 'settings'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code='approval:opinion:approve-tab');

INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612200000000005, 'approval:opinion:reject-tab', '驳回意见', 3, 202612200000000003, 1,
       '驳回分组页签', NOW(), NOW(), 0, 'settings'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code='approval:opinion:reject-tab');

INSERT IGNORE INTO sso_ms.sso_permission
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
SELECT 202612200000000006, 'approval:opinion:manage', '管理意见', 2, 202612200000000003, 2,
       '新增/编辑/删除常用意见', NOW(), NOW(), 0, 'settings'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sso_ms.sso_permission WHERE code='approval:opinion:manage');

-- ============================ 4. 授权员工自助 + 超管 ============================
INSERT IGNORE INTO sso_ms.sso_role_permission (`role_id`,`permission_id`)
SELECT r.`id`, p.`id`
FROM sso_ms.sso_role r
JOIN sso_ms.sso_permission p ON p.`deleted`=0 AND p.`code` IN (
  'approval:delegate:view','approval:delegate:manage',
  'approval:opinion:view','approval:opinion:manage',
  'approval:opinion:approve-tab','approval:opinion:reject-tab')
WHERE r.`deleted`=0 AND r.`code` IN ('EMPLOYEE_SELF','SUPER_ADMIN');

-- ============================ 验证 ============================
SELECT code,name,type,parent_id FROM sso_ms.sso_permission
WHERE code LIKE 'approval:delegate:%' OR code LIKE 'approval:opinion:%' ORDER BY id;
SELECT r.code AS role, p.code AS perm
FROM sso_ms.sso_role_permission rp
JOIN sso_ms.sso_role r ON r.id=rp.role_id
JOIN sso_ms.sso_permission p ON p.id=rp.permission_id
WHERE p.code LIKE 'approval:delegate:%' OR p.code LIKE 'approval:opinion:%'
ORDER BY r.code, p.code;
