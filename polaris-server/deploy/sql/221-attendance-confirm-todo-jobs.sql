-- 批次 221：月度考勤确认待办 + 两条调度
-- 1) 每月 1 号：给每个在职员工发一条「确认上月考勤」待办，提示 3 号 12:00 前未确认将自动确认；
--    待办点击深链 /attendance?tab=monthly&mine=1&month=YYYY-MM，员工无需「员工考勤汇总」管理权限即可确认本人考勤。
-- 2) 每月 3 号 12:00：自动确认上月未确认的考勤，并逐人精确置读对应待办。
-- 幂等：权限点/规则/job 均用固定 ID + INSERT IGNORE；授权用 INSERT IGNORE。执行前留备份。

-- ============ 一、权限点 + 角色授权（sso_ms） ============
USE sso_ms;

CREATE TABLE IF NOT EXISTS bak_221_sso_permission AS SELECT * FROM sso_permission WHERE 1 = 0;
CREATE TABLE IF NOT EXISTS bak_221_sso_role_permission AS SELECT * FROM sso_role_permission WHERE 1 = 0;

INSERT INTO bak_221_sso_permission
SELECT p.* FROM sso_permission p WHERE p.code = 'attendance:my:month-confirm'
  AND NOT EXISTS (SELECT 1 FROM bak_221_sso_permission b WHERE b.id = p.id);

-- 员工本人确认考勤：按钮型权限，挂在「我的考勤」(id=440) 下
INSERT IGNORE INTO `sso_permission`
(`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`deleted`,`created_at`,`updated_at`,`app_code`)
VALUES (202612130000000001,'attendance:my:month-confirm','本人确认考勤',2,202612090000000440,14,
        '员工从待办确认本人月度考勤（无需员工考勤汇总管理权限）',0,NOW(),NOW(),'ehr');

-- 授权给所有角色（含超管），凡有员工身份者均可确认本人考勤；INSERT IGNORE 幂等，不移除任何已有授权
INSERT IGNORE INTO `sso_role_permission` (`role_id`,`permission_id`)
SELECT r.id, 202612130000000001 FROM `sso_role` r WHERE r.deleted = 0;

-- ============ 二、消息规则（settings） ============
USE settings;

CREATE TABLE IF NOT EXISTS bak_221_cfg_notice_rule AS SELECT * FROM cfg_notice_rule WHERE 1 = 0;
INSERT INTO bak_221_cfg_notice_rule
SELECT r.* FROM cfg_notice_rule r WHERE r.code = 'ehr.attendance.month-confirm'
  AND NOT EXISTS (SELECT 1 FROM bak_221_cfg_notice_rule b WHERE b.id = r.id);

INSERT IGNORE INTO `cfg_notice_rule`
(`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`)
VALUES (11461,'ehr.attendance.month-confirm','ehr','人事中心','月度考勤确认待办',
        '待办：确认 {month} 月度考勤',
        '请确认 {month} 月度考勤。每月 3 号 12:00 前未确认的，系统将自动确认。点击本待办可直接查看并确认本人考勤。',
        1,0,1,1,21,'','',0,NOW(),NOW());

-- ============ 三、调度注册（polaris_job） ============
USE polaris_job;

CREATE TABLE IF NOT EXISTS bak_221_job_info AS SELECT * FROM job_info WHERE 1 = 0;
INSERT INTO bak_221_job_info
SELECT j.* FROM job_info j WHERE j.handler IN ('attendanceConfirmNotice','attendanceConfirmAuto')
  AND NOT EXISTS (SELECT 1 FROM bak_221_job_info b WHERE b.id = j.id);

-- 每月 1 号 09:00 发确认待办
INSERT IGNORE INTO `job_info`
(`id`,`app_code`,`name`,`handler`,`description`,`trigger_type`,`cron_expr`,`interval_sec`,`timeout_sec`,`retry_times`,`retry_interval_sec`,`route_strategy`,`block_strategy`,`params`,`status`,`next_fire_time`,`owner_account_id`,`lock_version`,`deleted`,`created_at`,`updated_at`)
VALUES (910000000000000030,'ehr','月度考勤确认待办','attendanceConfirmNotice',
        '每月 1 号 09:00 给每个在职员工发一条确认上月考勤的待办（提示 3 号 12:00 前未确认自动确认）',
        'CRON','0 0 9 1 * ?',NULL,1800,0,30,'ROUND','DISCARD','{}',1,'2027-01-01 09:00:00',NULL,0,0,NOW(),NOW());

-- 每月 3 号 12:00 自动确认未确认考勤
INSERT IGNORE INTO `job_info`
(`id`,`app_code`,`name`,`handler`,`description`,`trigger_type`,`cron_expr`,`interval_sec`,`timeout_sec`,`retry_times`,`retry_interval_sec`,`route_strategy`,`block_strategy`,`params`,`status`,`next_fire_time`,`owner_account_id`,`lock_version`,`deleted`,`created_at`,`updated_at`)
VALUES (910000000000000031,'ehr','月度考勤自动确认','attendanceConfirmAuto',
        '每月 3 号 12:00 自动确认上月仍未确认的考勤，并逐人精确置读确认待办',
        'CRON','0 0 12 3 * ?',NULL,1800,0,30,'ROUND','DISCARD','{}',1,'2027-01-03 12:00:00',NULL,0,0,NOW(),NOW());

-- ============ 核对 ============
SELECT id,code,name FROM sso_ms.sso_permission WHERE code='attendance:my:month-confirm';
SELECT COUNT(*) AS granted_roles FROM sso_ms.sso_role_permission WHERE permission_id=202612130000000001;
SELECT id,code,enabled,channel FROM settings.cfg_notice_rule WHERE code='ehr.attendance.month-confirm';
SELECT id,handler,cron_expr,next_fire_time,status FROM polaris_job.job_info WHERE handler IN ('attendanceConfirmNotice','attendanceConfirmAuto');
