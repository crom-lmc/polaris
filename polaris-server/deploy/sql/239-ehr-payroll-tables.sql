-- 239 HR-财务发薪闭环：EHR 三张新表（2026-12-13）
-- 需求：HR 发起薪资核算单 → 两级审批 → 推财务生成应付/付款/工资费用凭证+社保费用凭证。
-- 口径（用户逐项确认）：档案五项收入=基本/岗位/补贴/绩效/工龄；扣款三项=社保/个税/其他；
--       凭证拆两张（工资费用/社保费用）；付款只到「生成付款单+标记已支付」。
-- 幂等：CREATE TABLE IF NOT EXISTS，可重复执行；均为新表，不改任何存量表。
-- 执行库：ehr。新表同步写入 ehr-service/schema.sql 以便全新部署自动建表。

USE ehr;

CREATE TABLE IF NOT EXISTS `ehr_salary_archive` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '关联 ehr_employee.id',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `name` varchar(64) DEFAULT '' COMMENT '姓名快照',
  `org_code` varchar(64) DEFAULT '' COMMENT '组织编码快照',
  `base_salary` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '基本工资',
  `position_salary` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '岗位工资',
  `allowance` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '补贴',
  `performance_salary` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '绩效',
  `seniority_salary` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '工龄',
  `bank_account` varchar(64) DEFAULT '' COMMENT '工资卡号快照',
  `bank_name` varchar(64) DEFAULT '' COMMENT '开户行快照',
  `bank_branch` varchar(128) DEFAULT '' COMMENT '支行快照',
  `effective_from` date DEFAULT NULL COMMENT '生效日期',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / INACTIVE',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_archive_employee` (`employee_id`, `deleted`),
  KEY `idx_archive_org` (`org_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工薪资档案（HR录入，含工资卡快照）';

CREATE TABLE IF NOT EXISTS `ehr_payroll` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `no` varchar(32) NOT NULL COMMENT '薪资单号 PAY-yyyyMM-XXXX',
  `period` varchar(7) NOT NULL COMMENT '核算月份 yyyy-MM',
  `title` varchar(128) DEFAULT '' COMMENT '标题',
  `head_count` int(11) NOT NULL DEFAULT '0' COMMENT '人数',
  `total_gross` decimal(14,2) NOT NULL DEFAULT '0.00' COMMENT '应发合计',
  `total_deduct` decimal(14,2) NOT NULL DEFAULT '0.00' COMMENT '扣款合计',
  `total_net` decimal(14,2) NOT NULL DEFAULT '0.00' COMMENT '实发合计',
  `applicant_id` bigint(20) DEFAULT NULL COMMENT '制单人账号ID',
  `applicant_name` varchar(64) DEFAULT '' COMMENT '制单人姓名快照',
  `dept` varchar(128) DEFAULT '' COMMENT '制单人部门',
  `org_code` varchar(64) DEFAULT '' COMMENT '组织编码',
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/APPROVING/REJECTED/FINANCE_PROCESSING/FINANCE_FAILED/PAID',
  `finance_status` varchar(16) NOT NULL DEFAULT 'NONE' COMMENT 'NONE/PENDING/SUCCESS/FAILED',
  `finance_error` varchar(500) DEFAULT '' COMMENT '最后一次财务处理错误',
  `finance_retry_count` int(11) NOT NULL DEFAULT '0' COMMENT '财务处理重试次数',
  `finance_processed_at` datetime DEFAULT NULL COMMENT '财务处理完成时间',
  `approval_instance_id` varchar(32) DEFAULT NULL COMMENT '审批实例号（回显用，非权威）',
  `can_withdraw` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否可撤回（后端下发）',
  `can_delete` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否可删除（后端下发）',
  `payable_no` varchar(64) DEFAULT '' COMMENT '财务应付单号',
  `payment_no` varchar(64) DEFAULT '' COMMENT '财务付款单号',
  `voucher_no` varchar(64) DEFAULT '' COMMENT '工资费用凭证号',
  `voucher_ss_no` varchar(64) DEFAULT '' COMMENT '社保费用凭证号',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payroll_no` (`no`),
  KEY `idx_payroll_period` (`period`),
  KEY `idx_hr_payroll_status` (`status`, `finance_status`),
  KEY `idx_payroll_applicant` (`applicant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='薪资核算单主表';

CREATE TABLE IF NOT EXISTS `ehr_payroll_item` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `payroll_id` bigint(20) NOT NULL COMMENT '关联 ehr_payroll.id',
  `employee_id` bigint(20) NOT NULL COMMENT '关联 ehr_employee.id',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `name` varchar(64) DEFAULT '' COMMENT '姓名快照',
  `org_code` varchar(64) DEFAULT '' COMMENT '组织编码快照',
  `base` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '基本工资',
  `position` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '岗位工资',
  `allowance` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '补贴',
  `performance` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '绩效',
  `seniority` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '工龄',
  `gross` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '应发合计',
  `social` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '社保扣款',
  `tax` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '个税扣款',
  `other_deduct` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '其他扣款',
  `net` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '实发',
  `bank_account` varchar(64) DEFAULT '' COMMENT '工资卡号快照',
  `bank_name` varchar(64) DEFAULT '' COMMENT '开户行快照',
  `payment_status` varchar(16) NOT NULL DEFAULT 'NONE' COMMENT 'NONE / PENDING / PAID / FAILED',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_item_payroll` (`payroll_id`),
  KEY `idx_item_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='薪资核算明细（每人一行）';

SELECT '239 ehr payroll tables done' AS result;
SHOW TABLES LIKE 'ehr_%payroll%';
