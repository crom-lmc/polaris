-- 246 薪资异动 + 发薪确认两次调度（2026-12-13）
-- 需求一：HR 录入薪资异动（奖金/奖项/上月少发补发/上月多发扣回），按核算月份并入薪资单。
-- 需求二：发薪日 10 号发「确认薪资」待办；12 号 18:00 员工未确认则系统自动确认并置读待办。
-- 幂等：建表 IF NOT EXISTS；存量表按 information_schema 判断后加列；权限/规则/调度固定 ID + INSERT IGNORE。
-- 执行库：ehr / sso_ms / settings / polaris_job（均在同一 MySQL 实例 106 上）。

-- ==================== 一、EHR 表结构 ====================
USE ehr;

CREATE TABLE IF NOT EXISTS `ehr_salary_change` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `name` varchar(64) DEFAULT '' COMMENT '姓名快照',
  `org_code` varchar(64) DEFAULT '' COMMENT '组织编码快照',
  `period` varchar(7) NOT NULL COMMENT '归属核算月份 yyyy-MM',
  `type` varchar(16) NOT NULL COMMENT 'BONUS/AWARD/REISSUE/DEDUCT',
  `reason` varchar(300) NOT NULL COMMENT '事由：奖项名称或上月多发/少发说明',
  `amount` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '金额（正数；扣回类型核算时取负数）',
  `source_no` varchar(64) DEFAULT '' COMMENT '奖项/来源单号',
  `occurrence_date` date DEFAULT NULL COMMENT '发生日期',
  `remark` varchar(500) DEFAULT '',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/APPLIED/VOID',
  `applicant_id` bigint(20) DEFAULT NULL,
  `applicant_name` varchar(64) DEFAULT '',
  `applied_payroll_no` varchar(64) DEFAULT '' COMMENT '并入的薪资单号',
  `applied_payroll_id` bigint(20) DEFAULT NULL COMMENT '并入的薪资单ID',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_salary_change_period` (`period`, `status`),
  KEY `idx_salary_change_employee` (`employee_id`, `period`),
  KEY `idx_salary_change_applied` (`applied_payroll_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='薪资异动：奖金/奖项/上月多发少发';

-- 存量明细表补列：MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS，逐列判断
SET @db = 'ehr';
SET @tbl = 'ehr_payroll_item';

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='bonus');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `bonus` decimal(12,2) NOT NULL DEFAULT ''0.00'' COMMENT ''薪资异动-奖励类合计'' AFTER `seniority`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='adjustment');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `adjustment` decimal(12,2) NOT NULL DEFAULT ''0.00'' COMMENT ''薪资异动-调整合计（扣回为负）'' AFTER `bonus`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='change_remark');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `change_remark` varchar(500) NOT NULL DEFAULT '''' COMMENT ''异动事由摘要'' AFTER `adjustment`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='confirm_status');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `confirm_status` varchar(16) NOT NULL DEFAULT ''PENDING'' COMMENT ''PENDING/CONFIRMED/AUTO_CONFIRMED'' AFTER `payment_status`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='confirmed_at');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `confirmed_at` datetime DEFAULT NULL COMMENT ''确认时间（含自动确认）'' AFTER `confirm_status`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='confirm_notice_at');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `confirm_notice_at` datetime DEFAULT NULL COMMENT ''确认待办发送时间，防重复'' AFTER `confirmed_at`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='confirm_remark');
SET @s = IF(@c=0, 'ALTER TABLE `ehr_payroll_item` ADD COLUMN `confirm_remark` varchar(500) NOT NULL DEFAULT '''' COMMENT ''员工确认备注/异议说明'' AFTER `confirm_notice_at`', 'SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 历史明细默认视为已确认（避免上线后 12 号把老数据全部自动确认）
UPDATE `ehr_payroll_item`
SET `confirm_status` = 'AUTO_CONFIRMED', `confirm_remark` = '历史数据迁移，视为已确认', `confirmed_at` = COALESCE(`updated_at`, NOW())
WHERE `confirm_status` = 'PENDING' AND `created_at` < '2026-12-13';

-- ==================== 二、权限（sso_ms） ====================
USE sso_ms;

CREATE TABLE IF NOT EXISTS `bak_246_sso_role_permission` LIKE `sso_role_permission`;
INSERT IGNORE INTO `bak_246_sso_role_permission`
SELECT rp.* FROM `sso_role_permission` rp
JOIN `sso_permission` p ON p.id = rp.permission_id AND p.deleted = 0
WHERE p.code IN ('payroll:change:manage','payroll:self:confirm');

INSERT IGNORE INTO `sso_permission`
(`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES
 (2026131300000001018,'payroll:change:manage','维护薪资异动',2,2026131300000001001,8,'录入奖金/奖项/上月多发少发',NOW(),NOW(),0,'ehr'),
 (2026131300000001019,'payroll:self:confirm','确认本人薪资',2,2026131300000001002,1,'员工确认本人薪资明细',NOW(),NOW(),0,'ehr');

-- 薪资异动：HR + 财务相关角色（与发薪管理一致），不触碰 EMPLOYEE_SELF 既有授权
INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT r.id, p.id FROM `sso_role` r
JOIN `sso_permission` p ON p.app_code='ehr' AND p.code='payroll:change:manage' AND p.deleted=0
WHERE r.code IN ('SUPER_ADMIN','EHR_ADMIN','EHR_STAFF','FINANCE_ADMIN','FINANCE_STAFF') AND r.deleted=0;

-- 确认本人薪资：加给 EMPLOYEE_SELF（全员自助基础角色，不收窄其他权限）
INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT r.id, p.id FROM `sso_role` r
JOIN `sso_permission` p ON p.app_code='ehr' AND p.code='payroll:self:confirm' AND p.deleted=0
WHERE r.code='EMPLOYEE_SELF' AND r.deleted=0;

-- ==================== 三、消息规则（settings） ====================
USE settings;

CREATE TABLE IF NOT EXISTS `bak_246_cfg_notice_rule` AS SELECT * FROM `cfg_notice_rule` WHERE 1=0;
INSERT INTO `bak_246_cfg_notice_rule`
SELECT r.* FROM `cfg_notice_rule` r WHERE r.code='ehr.payroll.confirm'
  AND NOT EXISTS (SELECT 1 FROM `bak_246_cfg_notice_rule` b WHERE b.id=r.id);

INSERT IGNORE INTO `cfg_notice_rule`
(`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,
 `receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`)
VALUES (2129141000000000004,'ehr.payroll.confirm','ehr','薪资中心','薪资确认待办',
        '待办：确认 {period} 薪资',
        '请确认 {period} 薪资明细。每月 12 号 18:00 前未确认的，系统将自动确认。点击本待办可查看并确认本人薪资。',
        1,0,1,1,84,'','',0,NOW(),NOW());

-- ==================== 四、调度注册（polaris_job） ====================
USE polaris_job;

CREATE TABLE IF NOT EXISTS `bak_246_job_info` AS SELECT * FROM `job_info` WHERE 1=0;
INSERT INTO `bak_246_job_info`
SELECT j.* FROM `job_info` j WHERE j.handler IN ('payrollConfirmNotice','payrollConfirmAuto')
  AND NOT EXISTS (SELECT 1 FROM `bak_246_job_info` b WHERE b.id=j.id);

-- 每月 10 号 09:00 发薪资确认待办
INSERT IGNORE INTO `job_info`
(`id`,`app_code`,`name`,`handler`,`description`,`trigger_type`,`cron_expr`,`interval_sec`,`timeout_sec`,`retry_times`,
 `retry_interval_sec`,`route_strategy`,`block_strategy`,`params`,`status`,`next_fire_time`,`owner_account_id`,
 `lock_version`,`deleted`,`created_at`,`updated_at`)
VALUES (910000000000000042,'ehr','薪资确认待办','payrollConfirmNotice',
        '每月 10 号 09:00 给已进入财务/发放环节的薪资单员工发确认待办（上月薪资，12 号 18:00 前未确认自动确认）',
        'CRON','0 0 9 10 * ?',NULL,1800,0,30,'ROUND','DISCARD','{}',1,'2027-01-10 09:00:00',NULL,0,0,NOW(),NOW());

-- 每月 12 号 18:00 自动确认
INSERT IGNORE INTO `job_info`
(`id`,`app_code`,`name`,`handler`,`description`,`trigger_type`,`cron_expr`,`interval_sec`,`timeout_sec`,`retry_times`,
 `retry_interval_sec`,`route_strategy`,`block_strategy`,`params`,`status`,`next_fire_time`,`owner_account_id`,
 `lock_version`,`deleted`,`created_at`,`updated_at`)
VALUES (910000000000000043,'ehr','薪资自动确认','payrollConfirmAuto',
        '每月 12 号 18:00 自动确认上月仍未确认的薪资明细，并逐人精确置读确认待办',
        'CRON','0 0 18 12 * ?',NULL,1800,0,30,'ROUND','DISCARD','{}',1,'2027-01-12 18:00:00',NULL,0,0,NOW(),NOW());

-- ==================== 五、核对 ====================
SELECT TABLE_NAME FROM information_schema.TABLES WHERE TABLE_SCHEMA='ehr' AND TABLE_NAME='ehr_salary_change';
SELECT COLUMN_NAME,COLUMN_TYPE FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA='ehr' AND TABLE_NAME='ehr_payroll_item'
  AND COLUMN_NAME IN ('bonus','adjustment','change_remark','confirm_status','confirmed_at','confirm_notice_at','confirm_remark');
SELECT id,code,type FROM sso_ms.sso_permission WHERE code IN ('payroll:change:manage','payroll:self:confirm');
SELECT id,code,channel,enabled FROM settings.cfg_notice_rule WHERE code='ehr.payroll.confirm';
SELECT id,handler,cron_expr,status FROM polaris_job.job_info WHERE handler IN ('payrollConfirmNotice','payrollConfirmAuto');
SELECT '246 salary change and confirm jobs done' AS result;
