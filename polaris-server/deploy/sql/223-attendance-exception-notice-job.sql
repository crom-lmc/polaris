-- 批次 223：前一工作日考勤异常消息调度
-- 1) 每个工作日 09:00 扫描「前一个工作日」的迟到/早退/迟到早退/缺卡/旷工员工，
--    每人发一条站内消息（kind=2），深链 EHR「我的打卡记录」并定位到异常日期。
-- 2) 消息中心点击查看即置读；本消息不进待办，不影响待办仅在业务办结后置读的规则。
-- 3) 同一员工同一工作日只发一条，重复调度/手动补跑由发送台账幂等拦截。
-- 幂等：固定 ID + INSERT IGNORE；执行前备份配置与调度数据。

-- ============ 一、发送台账（ehr） ============
USE ehr;

CREATE TABLE IF NOT EXISTS `ehr_attendance_exception_notice` (
  `id` bigint(20) NOT NULL COMMENT '主键（雪花ID）',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `receiver_id` bigint(20) NOT NULL COMMENT '接收人账号ID',
  `work_date` date NOT NULL COMMENT '考勤日',
  `biz_type` varchar(64) NOT NULL COMMENT '消息业务类型',
  `biz_id` varchar(128) NOT NULL COMMENT '业务ID：员工ID|考勤日',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次发送时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_att_exception_notice` (`receiver_id`, `work_date`, `biz_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考勤异常站内消息发送台账（幂等）';

-- ============ 二、消息规则（settings） ============
USE settings;

CREATE TABLE IF NOT EXISTS bak_223_cfg_notice_rule AS SELECT * FROM cfg_notice_rule WHERE 1 = 0;
INSERT INTO bak_223_cfg_notice_rule
SELECT r.* FROM cfg_notice_rule r WHERE r.code = 'ehr.attendance.exception-notice'
  AND NOT EXISTS (SELECT 1 FROM bak_223_cfg_notice_rule b WHERE b.id = r.id);

INSERT IGNORE INTO `cfg_notice_rule`
(`id`,`code`,`app_code`,`module`,`name`,`title_tpl`,`content_tpl`,`channel`,`email`,`enabled`,`built_in`,`sort`,`receiver_account_ids`,`receiver_org_ids`,`deleted`,`created_at`,`updated_at`)
VALUES (11462,'ehr.attendance.exception-notice','ehr','人事中心','考勤异常提醒',
        '考勤异常提醒 · {date}',
        '您 {date} 的考勤存在异常：{detail}。点击查看本人打卡记录并补卡或核对。',
        2,0,1,1,22,'','',0,NOW(),NOW());

-- ============ 三、调度注册（polaris_job） ============
USE polaris_job;

CREATE TABLE IF NOT EXISTS bak_223_job_info AS SELECT * FROM job_info WHERE 1 = 0;
INSERT INTO bak_223_job_info
SELECT j.* FROM job_info j WHERE j.handler = 'attendanceExceptionNotice'
  AND NOT EXISTS (SELECT 1 FROM bak_223_job_info b WHERE b.id = j.id);

INSERT IGNORE INTO `job_info`
(`id`,`app_code`,`name`,`handler`,`description`,`trigger_type`,`cron_expr`,`interval_sec`,`timeout_sec`,`retry_times`,`retry_interval_sec`,`route_strategy`,`block_strategy`,`params`,`status`,`next_fire_time`,`owner_account_id`,`lock_version`,`deleted`,`created_at`,`updated_at`)
VALUES (910000000000000032,'ehr','考勤异常提醒','attendanceExceptionNotice',
        '每个工作日 09:00 扫描前一个工作日的迟到/早退/缺卡等异常，给员工发一条点击查看即已读的站内消息',
        'CRON','0 0 9 * * ?',NULL,1800,0,30,'ROUND','DISCARD','{}',1,'2026-12-13 09:00:00',NULL,0,0,NOW(),NOW());

-- ============ 核对 ============
SELECT id, employee_id, receiver_id, work_date, biz_id FROM ehr.ehr_attendance_exception_notice LIMIT 5;
SELECT id, code, enabled, channel FROM settings.cfg_notice_rule WHERE code = 'ehr.attendance.exception-notice';
SELECT id, handler, cron_expr, next_fire_time, status FROM polaris_job.job_info WHERE handler = 'attendanceExceptionNotice';
