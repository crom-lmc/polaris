-- EHR 全量结构基线（MySQL 5.7）
-- 2026-11-16 从本地 ehr 数据库导出；不含过程备份表。
-- 可重复执行，不包含 DROP/ALTER，不用于存量库升级。

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_announcement` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `announcement_no` varchar(64) NOT NULL DEFAULT '' COMMENT '业务编号，按 settings 单号规则生成（前缀 NOTICE）',
  `title` varchar(200) NOT NULL COMMENT '标题',
  `summary` varchar(500) DEFAULT '' COMMENT '摘要（列表展示）',
  `category` varchar(32) NOT NULL DEFAULT 'OTHER' COMMENT 'HOLIDAY节假日/COMMENDATION表彰/DEPARTMENT部门/POLICY制度/OTHER其他',
  `content` longtext COMMENT '富文本正文（HTML）',
  `target_type` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0全员（集团） 1按部门',
  `target_org_ids` varchar(1000) DEFAULT '' COMMENT '目标组织ID，逗号分隔；全员时为空',
  `target_org_names` varchar(1000) DEFAULT '' COMMENT '目标组织名称快照，逗号分隔',
  `pinned` tinyint(4) NOT NULL DEFAULT '0' COMMENT '1置顶',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0编辑中 1已发布 2已下架',
  `publish_at` datetime DEFAULT NULL COMMENT '发布时间',
  `offline_at` datetime DEFAULT NULL COMMENT '下架时间',
  `publisher_account_id` bigint(20) DEFAULT NULL COMMENT '发布人账号ID',
  `publisher_name` varchar(64) DEFAULT '' COMMENT '发布人登录名快照',
  `read_count` int(11) NOT NULL DEFAULT '0' COMMENT '阅读人数',
  `target_count` int(11) NOT NULL DEFAULT '0' COMMENT '应读人数（发布时快照）',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_ann_status` (`status`,`pinned`,`publish_at`),
  KEY `idx_ann_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='内部通知';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_announcement_read` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `announcement_id` bigint(20) NOT NULL COMMENT '通知ID',
  `account_id` bigint(20) NOT NULL COMMENT '账号ID',
  `read_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次阅读时间',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ann_read` (`announcement_id`,`account_id`),
  KEY `idx_ann_read_account` (`account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='内部通知阅读记录';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `announcement_attachment` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `announcement_id` bigint(20) NOT NULL DEFAULT '0' COMMENT '所属通知ID，0表示编辑中的临时附件',
  `file_id` bigint(20) NOT NULL COMMENT '统一文件服务文件ID（file_object.id）',
  `file_name` varchar(255) NOT NULL DEFAULT '',
  `size` bigint(20) NOT NULL DEFAULT '0',
  `mime` varchar(128) NOT NULL DEFAULT '',
  `uploaded_by` bigint(20) DEFAULT NULL,
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_ann_attach` (`announcement_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='内部通知附件（统一文件服务）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_annual_leave_policy` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `name` varchar(64) NOT NULL COMMENT '策略名称',
  `enabled` tinyint(4) NOT NULL DEFAULT '1' COMMENT '1启用 0停用',
  `tier1_years` int(11) NOT NULL DEFAULT '1' COMMENT '第一档起始累计工龄（年）',
  `tier1_days` decimal(4,1) NOT NULL DEFAULT '5.0' COMMENT '第一档年假天数',
  `tier2_years` int(11) NOT NULL DEFAULT '10' COMMENT '第二档起始累计工龄',
  `tier2_days` decimal(4,1) NOT NULL DEFAULT '10.0' COMMENT '第二档年假天数',
  `tier3_years` int(11) NOT NULL DEFAULT '20' COMMENT '第三档起始累计工龄',
  `tier3_days` decimal(4,1) NOT NULL DEFAULT '15.0' COMMENT '第三档年假天数',
  `carryover_enabled` tinyint(4) NOT NULL DEFAULT '1' COMMENT '是否允许结转',
  `carryover_max_days` decimal(4,1) NOT NULL DEFAULT '5.0' COMMENT '最多结转天数',
  `carryover_expire_month` int(11) NOT NULL DEFAULT '3' COMMENT '结转额度失效月份（次年）',
  `effective_from` date DEFAULT NULL COMMENT '生效起始日',
  `remark` varchar(255) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_annual_policy_enabled` (`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='法定年假策略（累计工龄档位/结转）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attachment` (
  `id` bigint(20) NOT NULL,
  `biz_type` varchar(32) NOT NULL COMMENT 'LEAVE/EMPLOYEE/CONTRACT/...',
  `biz_id` bigint(20) NOT NULL,
  `file_name` varchar(255) NOT NULL,
  `file_key` varchar(255) NOT NULL COMMENT '存储 key，不暴露真实路径',
  `file_id` bigint(20) DEFAULT NULL COMMENT '统一文件服务文件ID；为空表示仍用旧的本地存储文件',
  `size` bigint(20) NOT NULL DEFAULT '0',
  `mime` varchar(128) DEFAULT '',
  `uploaded_by` bigint(20) DEFAULT NULL,
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_attach_biz` (`biz_type`,`biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业务附件';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_correction` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL,
  `work_date` date NOT NULL,
  `type` varchar(16) NOT NULL DEFAULT 'MISSING_PUNCH' COMMENT 'MISSING_PUNCH补卡/OVERTIME_PUNCH加班补卡',
  `punch_type` varchar(8) NOT NULL COMMENT 'IN/OUT',
  `punch_time` datetime NOT NULL COMMENT '补卡时间',
  `overtime_id` bigint(20) DEFAULT NULL COMMENT '关联加班单',
  `hours` decimal(5,2) DEFAULT NULL COMMENT '补录加班小时',
  `reason` varchar(255) NOT NULL,
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0待审批/1已通过/2已驳回/3已撤销',
  `approval_instance_id` bigint(20) DEFAULT NULL,
  `applicant_account_id` bigint(20) DEFAULT NULL,
  `applicant_name` varchar(64) DEFAULT '',
  `approve_note` varchar(255) DEFAULT '',
  `approved_at` datetime DEFAULT NULL,
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `correction_no` varchar(32) DEFAULT NULL COMMENT '补卡单号（配置中心规则生成）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_correction_no` (`correction_no`),
  KEY `idx_correction_emp_date` (`employee_id`,`work_date`),
  KEY `idx_correction_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='补卡申请（缺卡默认待补，不直接记旷工）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_daily` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL,
  `work_date` date NOT NULL,
  `rule_id` bigint(20) DEFAULT NULL COMMENT '当日命中的规则（快照后规则改动不影响历史）',
  `rule_snapshot` text COMMENT '规则快照JSON',
  `shift_start` time DEFAULT NULL,
  `shift_end` time DEFAULT NULL,
  `first_in` datetime DEFAULT NULL COMMENT '当日首次上班打卡',
  `last_out` datetime DEFAULT NULL COMMENT '当日末次下班打卡',
  `late_minutes` int(11) NOT NULL DEFAULT '0',
  `early_minutes` int(11) NOT NULL DEFAULT '0',
  `absent_minutes` int(11) NOT NULL DEFAULT '0',
  `absent_hours` decimal(5,2) NOT NULL DEFAULT '0.00' COMMENT '实际分钟/60',
  `work_minutes` int(11) NOT NULL DEFAULT '0',
  `overtime_minutes` int(11) NOT NULL DEFAULT '0',
  `day_type` varchar(16) NOT NULL DEFAULT 'WORKDAY' COMMENT 'WORKDAY/REST/LEGAL_HOLIDAY',
  `status` varchar(24) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/LATE/EARLY/LATE_EARLY/ABSENT/MISSING_PUNCH/LEAVE/REST/HOLIDAY',
  `leave_id` bigint(20) DEFAULT NULL,
  `leave_type` varchar(16) DEFAULT NULL,
  `correction_status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0无/1补卡审批中/2已补卡',
  `remark` varchar(255) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_daily_emp_date` (`employee_id`,`work_date`),
  KEY `idx_daily_date` (`work_date`),
  KEY `idx_daily_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考勤日结果';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_mock_log` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `mock_date` date NOT NULL COMMENT '生成的目标日期',
  `punch_count` int(11) NOT NULL DEFAULT '0',
  `absent_count` int(11) NOT NULL DEFAULT '0',
  `overtime_count` int(11) NOT NULL DEFAULT '0',
  `detail` varchar(1000) DEFAULT '',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_mock_date` (`mock_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模拟考勤生成日志';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_month` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `month` varchar(7) NOT NULL COMMENT '考勤月份：yyyy-MM',
  `should_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '应出勤天数',
  `actual_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '实际出勤天数',
  `leave_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '请假天数',
  `overtime_hours` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '加班小时数',
  `absent_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '缺勤天数',
  `late_minutes` int(11) NOT NULL DEFAULT '0' COMMENT '迟到分钟数合计',
  `early_minutes` int(11) NOT NULL DEFAULT '0' COMMENT '早退分钟数合计',
  `absent_hours` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '缺勤小时数（按实际分钟/60，不向上取整）',
  `work_hours` decimal(7,2) NOT NULL DEFAULT '0.00' COMMENT '实际出勤小时数',
  `confirmed` tinyint(4) NOT NULL DEFAULT '0' COMMENT 'HR 是否已确认：0未确认/1已确认',
  `unlock_reason` varchar(255) DEFAULT '' COMMENT '最近一次解锁原因',
  `unlocked_at` datetime DEFAULT NULL COMMENT '最近一次解锁时间',
  `unlocked_by` bigint(20) DEFAULT NULL COMMENT '最近一次解锁操作人统一账号ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_att_month_emp` (`employee_id`,`month`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='月度考勤汇总';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_punch` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `punch_time` datetime NOT NULL COMMENT '打卡时间',
  `punch_type` varchar(8) DEFAULT NULL COMMENT 'IN/OUT，空=自动判定',
  `source` varchar(16) NOT NULL DEFAULT 'DEVICE' COMMENT 'DEVICE/MOCK/MANUAL/CORRECTION',
  `device_no` varchar(64) DEFAULT '' COMMENT '设备号',
  `location` varchar(128) DEFAULT '' COMMENT '打卡地点',
  `remark` varchar(255) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_punch_emp_time` (`employee_id`,`punch_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='打卡流水';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_rule` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `code` varchar(32) NOT NULL COMMENT '规则编码',
  `name` varchar(64) NOT NULL COMMENT '规则名称',
  `status` tinyint(4) NOT NULL DEFAULT '1' COMMENT '1启用 0停用',
  `work_start` time NOT NULL COMMENT '上班时间',
  `work_end` time NOT NULL COMMENT '下班时间',
  `rest_start` time DEFAULT NULL COMMENT '午休开始',
  `rest_end` time DEFAULT NULL COMMENT '午休结束',
  `work_hours` decimal(4,2) NOT NULL DEFAULT '8.00' COMMENT '标准工作时长（小时）',
  `late_grace` int(11) NOT NULL DEFAULT '0' COMMENT '迟到宽容分钟',
  `early_grace` int(11) NOT NULL DEFAULT '0' COMMENT '早退宽容分钟',
  `absent_min_minutes` int(11) NOT NULL DEFAULT '0' COMMENT '缺勤起算最小分钟（0=按实际）',
  `flexible` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否弹性工时',
  `cross_day` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否跨天班次',
  `require_punch` tinyint(4) NOT NULL DEFAULT '1' COMMENT '是否需要打卡',
  `color` varchar(16) NOT NULL DEFAULT '#1677ff' COMMENT '看板颜色',
  `remark` varchar(255) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_att_rule_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考勤规则';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_rule_scope` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `rule_id` bigint(20) NOT NULL COMMENT '规则ID',
  `scope_type` varchar(16) NOT NULL COMMENT 'ALL/ORG/EMPLOYEE',
  `scope_id` bigint(20) NOT NULL DEFAULT '0' COMMENT '组织ID或员工ID，ALL 为 0',
  `priority` int(11) NOT NULL DEFAULT '0' COMMENT '优先级，越大越优先',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_rule_scope` (`rule_id`,`scope_type`,`scope_id`),
  KEY `idx_rule_scope_target` (`scope_type`,`scope_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考勤规则适用范围（员工>部门>全员）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_attendance_rule_segment` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `rule_id` bigint(20) NOT NULL COMMENT '规则ID',
  `seq` int(11) NOT NULL DEFAULT '1' COMMENT '顺序',
  `name` varchar(32) NOT NULL DEFAULT '' COMMENT '时间段名称',
  `start_time` time NOT NULL,
  `end_time` time NOT NULL,
  `work_minutes` int(11) NOT NULL DEFAULT '0' COMMENT '该段计工作时长（分钟）',
  `need_punch` tinyint(4) NOT NULL DEFAULT '1' COMMENT '是否需要打卡',
  `cross_day` tinyint(4) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  KEY `idx_rule_segment_rule` (`rule_id`,`seq`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考勤规则时间段（一天可多段）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_candidate` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `name` varchar(64) NOT NULL COMMENT '候选人姓名',
  `mobile` varchar(32) DEFAULT '' COMMENT '手机号',
  `email` varchar(128) DEFAULT '' COMMENT '邮箱',
  `source` varchar(32) DEFAULT 'OTHER' COMMENT '来源：REFERRAL内推/HEADHUNTER猎头/WEBSITE官网/JOB_BOARD招聘网站/OTHER其他',
  `position` varchar(64) NOT NULL COMMENT '应聘职位',
  `org_id` bigint(20) DEFAULT NULL COMMENT '用人部门（组织节点ID）',
  `stage` varchar(16) NOT NULL DEFAULT 'RESUME' COMMENT '阶段：RESUME简历筛选/INTERVIEW面试中/OFFER录用中/REJECTED已淘汰',
  `owner_id` bigint(20) DEFAULT NULL COMMENT '招聘负责人统一账号ID',
  `owner_name` varchar(64) DEFAULT '' COMMENT '招聘负责人姓名快照',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `job_id` bigint(20) DEFAULT NULL COMMENT '关联招聘职位ID（门户投递）',
  `gender` tinyint(4) DEFAULT NULL COMMENT '0未知/1男/2女',
  `birthday` date DEFAULT NULL COMMENT '出生日期',
  `education` varchar(32) DEFAULT '' COMMENT '最高学历',
  `school` varchar(128) DEFAULT '' COMMENT '毕业院校',
  `major` varchar(128) DEFAULT '' COMMENT '专业',
  `work_years` decimal(4,1) DEFAULT NULL COMMENT '工作年限',
  `current_company` varchar(128) DEFAULT '' COMMENT '当前/最近公司',
  `expected_salary` decimal(12,2) DEFAULT NULL COMMENT '期望月薪',
  `id_card` varchar(32) DEFAULT '' COMMENT '证件号（仅 HR 录入，不对外）',
  `resume_file_id` bigint(20) DEFAULT NULL COMMENT '主简历附件ID（ehr_attachment，biz_type=CANDIDATE）',
  `employee_id` bigint(20) DEFAULT NULL COMMENT '建档后回写员工ID',
  `track_code` varchar(24) DEFAULT '' COMMENT '门户投递查询码',
  `apply_key` varchar(128) DEFAULT NULL COMMENT '投递幂等键 jobId:mobileHash',
  `applied_at` datetime DEFAULT NULL COMMENT '投递时间',
  `last_stage_at` datetime DEFAULT NULL COMMENT '最近阶段变更时间',
  `consent_at` datetime DEFAULT NULL COMMENT '隐私声明同意时间',
  `consent_version` varchar(16) DEFAULT '' COMMENT '隐私声明版本',
  `retain_until` date DEFAULT NULL COMMENT '简历保留截止日（默认投递日+180天）',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `candidate_no` varchar(32) DEFAULT NULL COMMENT '候选人编号（配置中心规则生成）',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_candidate_apply_key` (`apply_key`),
  UNIQUE KEY `uk_candidate_no` (`candidate_no`),
  KEY `idx_candidate_stage` (`stage`),
  KEY `idx_candidate_owner` (`owner_id`),
  KEY `idx_candidate_org` (`org_id`),
  KEY `idx_candidate_job` (`job_id`),
  KEY `idx_candidate_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='招聘候选人';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_candidate_comm` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `candidate_id` bigint(20) NOT NULL COMMENT '候选人ID',
  `type` varchar(16) NOT NULL DEFAULT 'PHONE' COMMENT 'OFFER_TALK薪资沟通/PHONE电话/OTHER其他',
  `content` varchar(500) NOT NULL COMMENT '沟通内容',
  `expected_salary` decimal(12,2) DEFAULT NULL COMMENT '沟通中确认的期望月薪',
  `occurred_at` datetime NOT NULL COMMENT '沟通时间',
  `operator_id` bigint(20) DEFAULT NULL COMMENT '操作人统一账号ID',
  `operator_name` varchar(64) DEFAULT '' COMMENT '操作人姓名',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `comm_no` varchar(32) DEFAULT NULL COMMENT '沟通记录单号（配置中心规则生成）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_comm_no` (`comm_no`),
  KEY `idx_comm_candidate` (`candidate_id`,`occurred_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='HR 与候选人沟通留痕';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_bank` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `bank` varchar(16) NOT NULL COMMENT '银行（字典 ehr.bank）',
  `account_no` varchar(32) NOT NULL COMMENT '卡号（8-32位数字）',
  `holder_name` varchar(64) DEFAULT '' COMMENT '持卡人',
  `branch` varchar(128) DEFAULT '' COMMENT '开户行/支行',
  `is_primary` tinyint(4) NOT NULL DEFAULT '0' COMMENT '1=工资卡（每档案至多一张，应用层保证）',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_empbank_emp` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工银行卡';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_change` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `employee_name` varchar(64) DEFAULT '' COMMENT '姓名快照',
  `org_id` bigint(20) DEFAULT NULL COMMENT '所属组织ID快照',
  `org_name` varchar(255) DEFAULT '' COMMENT '所属组织全路径快照',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0审批中 1已生效 2已驳回 3已撤销',
  `applicant_account_id` bigint(20) DEFAULT NULL COMMENT '提交人账号ID',
  `applicant_name` varchar(64) DEFAULT '' COMMENT '提交人姓名快照',
  `base_changes` int(11) NOT NULL DEFAULT '0' COMMENT '基本信息变更字段数（列表概览冗余）',
  `add_count` int(11) NOT NULL DEFAULT '0' COMMENT '子表新增行数（列表概览冗余）',
  `mod_count` int(11) NOT NULL DEFAULT '0' COMMENT '子表修改行数（列表概览冗余）',
  `del_count` int(11) NOT NULL DEFAULT '0' COMMENT '子表删除行数（列表概览冗余）',
  `approval_instance_id` bigint(20) DEFAULT NULL COMMENT '审批中心实例ID（回调幂等比对用；流程结束保留痕迹）',
  `remark` varchar(255) DEFAULT '' COMMENT '备注（驳回原因等）',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_ec_emp` (`employee_id`,`status`),
  KEY `idx_ec_status` (`status`),
  KEY `idx_ec_instance` (`approval_instance_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人员信息变更单（主表）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_change_field` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `change_id` bigint(20) NOT NULL COMMENT '变更单ID（ehr_emp_change.id）',
  `field_key` varchar(32) NOT NULL COMMENT '字段键（与 ehr_employee 列对应，如 mobile）',
  `field_label` varchar(32) NOT NULL COMMENT '字段名快照（如 手机号）',
  `old_value` varchar(500) DEFAULT '' COMMENT '变更前（提交时档案值；空串表示原本为空）',
  `new_value` varchar(500) DEFAULT '' COMMENT '变更后（本次申请值）',
  `seq` int(11) NOT NULL DEFAULT '0' COMMENT '展示顺序（与变更表单字段顺序一致）',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_ecf_change` (`change_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人员信息变更·基本信息字段明细';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_change_row` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `change_id` bigint(20) NOT NULL COMMENT '变更单ID（ehr_emp_change.id）',
  `list_type` varchar(16) NOT NULL COMMENT 'BANK 银行卡 / EDUCATION 教育背景 / WORK 工作经历 / FAMILY 家庭成员',
  `row_key` varchar(64) DEFAULT '' COMMENT '原行ID（ehr_emp_bank 等子表主键）；ADD 行为空',
  `op` varchar(8) NOT NULL COMMENT 'ADD 新增 / DEL 删除 / MOD 修改',
  `old_json` text COMMENT '变更前行快照（JSON，含字典展示名；ADD 为 NULL）',
  `new_json` text COMMENT '变更后行快照（JSON，含字典展示名；DEL 为 NULL）',
  `seq` int(11) NOT NULL DEFAULT '0' COMMENT '展示顺序（沿用档案展示顺序，新增行排最后）',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_ecr_change` (`change_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人员信息变更·子表行明细';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_contract` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `contract_no` varchar(64) DEFAULT '' COMMENT '合同编号',
  `contract_type` varchar(16) NOT NULL COMMENT '合同类型：FIXED固定期限/UNFIXED无固定期限/INTERN实习/LABOR劳务',
  `start_date` date NOT NULL COMMENT '合同开始日期',
  `end_date` date DEFAULT NULL COMMENT '合同结束日期（无固定期限为空）',
  `sign_date` date DEFAULT NULL COMMENT '签订日期',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE生效/PENDING续签审批中/TERMINATING终止审批中/EXPIRED已到期/RENEWED已续签/TERMINATED已终止',
  `renew_from_id` bigint(20) DEFAULT NULL COMMENT '续签来源合同ID（PENDING 行使用）',
  `file_id` bigint(20) DEFAULT NULL COMMENT '合同附件ID（ehr_attachment）',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  KEY `idx_contract_emp` (`employee_id`),
  KEY `idx_contract_end` (`end_date`),
  KEY `idx_contract_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工合同（起止日期/类型/状态/续签）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_education` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `school` varchar(128) NOT NULL COMMENT '学校',
  `major` varchar(128) DEFAULT '' COMMENT '专业',
  `degree` varchar(16) NOT NULL COMMENT '学历（字典 ehr.education）',
  `start_date` date DEFAULT NULL COMMENT '入学日期',
  `end_date` date DEFAULT NULL COMMENT '毕业日期（null=至今）',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_empedu_emp` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工教育背景';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_family` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `relation` varchar(16) NOT NULL COMMENT '关系（字典 ehr.family_relation）',
  `name` varchar(64) NOT NULL COMMENT '姓名',
  `company` varchar(128) DEFAULT '' COMMENT '工作单位',
  `phone` varchar(32) DEFAULT '' COMMENT '联系电话',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_empfam_emp` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工家庭成员';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_emp_work` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `company` varchar(128) NOT NULL COMMENT '工作单位',
  `position` varchar(64) DEFAULT '' COMMENT '职位',
  `start_date` date DEFAULT NULL COMMENT '开始日期',
  `end_date` date DEFAULT NULL COMMENT '结束日期（null=至今）',
  `leave_reason` varchar(255) DEFAULT '' COMMENT '离职原因',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_empwork_emp` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工工作经历';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_employee` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `emp_no` varchar(32) NOT NULL COMMENT '工号（唯一）',
  `name` varchar(64) NOT NULL COMMENT '姓名',
  `gender` tinyint(4) NOT NULL DEFAULT '1' COMMENT '1男 2女 0未知',
  `mobile` varchar(32) DEFAULT '' COMMENT '手机号',
  `email` varchar(128) DEFAULT '' COMMENT '邮箱（开户时优先生成登录名）',
  `native_place` varchar(128) DEFAULT '' COMMENT '籍贯（省市区+详细地址拼接展示值）',
  `native_province` varchar(32) DEFAULT '' COMMENT '籍贯-省（身份证地址码自动带出）',
  `native_city` varchar(32) DEFAULT '' COMMENT '籍贯-市（身份证地址码自动带出，禁改）',
  `native_district` varchar(32) DEFAULT '' COMMENT '籍贯-区/县（身份证地址码自动带出，禁改）',
  `native_detail` varchar(128) DEFAULT '' COMMENT '籍贯-详细地址',
  `social_city` varchar(64) DEFAULT '' COMMENT '参保城市（社保配置按此匹配）',
  `id_card` varchar(18) DEFAULT '' COMMENT '18位身份证号（应用层校验码+查重）',
  `birthday` date DEFAULT NULL COMMENT '出生日期（年龄动态计算不落库）',
  `nation` varchar(16) DEFAULT '' COMMENT '民族（字典 general.nation）',
  `marital_status` varchar(16) DEFAULT '' COMMENT '婚姻状况（字典 ehr.marital_status）',
  `political_status` varchar(16) DEFAULT '' COMMENT '政治面貌（字典 ehr.political_status）',
  `education` varchar(16) DEFAULT '' COMMENT '最高学历（字典 ehr.education）',
  `emergency_contact` varchar(64) DEFAULT '' COMMENT '紧急联系人',
  `emergency_phone` varchar(32) DEFAULT '' COMMENT '紧急联系电话',
  `current_address` varchar(255) DEFAULT '' COMMENT '现居住址',
  `org_id` bigint(20) NOT NULL COMMENT '所属组织节点（任意层级均可挂人）',
  `org_code` varchar(32) DEFAULT NULL,
  `position` varchar(64) DEFAULT '' COMMENT '职位',
  `hire_date` date DEFAULT NULL COMMENT '入职日期',
  `status` tinyint(4) NOT NULL DEFAULT '1' COMMENT '10待入职 20入职审批中 25入职审批通过 30试用期 40在职 50离职中 60已离职',
  `resign_date` date DEFAULT NULL COMMENT '离职日期（status=2 时必填）',
  `resign_reason` varchar(255) DEFAULT '' COMMENT '离职原因',
  `account_id` bigint(20) DEFAULT NULL COMMENT '统一账号中心账户ID',
  `account_username` varchar(64) DEFAULT '' COMMENT '登录名快照',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `onboard_step` int(11) DEFAULT NULL COMMENT '入职审批进度：0 待用人部门 / 1 待人事主管 / 2 已通过 / -1 已驳回',
  `onboard_approvals` text COMMENT '入职审批记录 JSON',
  `regularize_status` int(11) DEFAULT NULL COMMENT '转正状态：1 待部门主管 / 2 待人事主管 / 3 已转正 / -1 已驳回',
  `regularize_approvals` text COMMENT '转正审批记录 JSON',
  `probation_months` tinyint(4) DEFAULT NULL COMMENT '试用期时长（月）：1-12；免试用期为 NULL',
  `exempt_probation` tinyint(4) DEFAULT NULL COMMENT '是否免试用期：1 免试用期，入职审批通过后直接转正式（40）',
  `expected_regularize_date` date DEFAULT NULL COMMENT '预计转正时间 = 入职日期 + 试用期月数；免试用期/缺失为 NULL',
  `source` varchar(16) NOT NULL DEFAULT 'MANUAL' COMMENT '来源 MANUAL/RECRUIT/PORTAL/IMPORT',
  `source_offer_id` bigint(20) DEFAULT NULL COMMENT '来源 Offer ID（招聘转入时写入）',
  `seniority_start_date` date DEFAULT NULL COMMENT '司龄起算日（默认入职日，HR 按核定结果维护）',
  `seniority_years` decimal(4,1) NOT NULL DEFAULT '0.0' COMMENT '当前司龄（整年，每日任务刷新）',
  `first_work_date` date DEFAULT NULL COMMENT '首次参加工作时间（HR 核定，累计工龄用于法定年假档位）',
  `seniority_confirmed_at` datetime DEFAULT NULL COMMENT '最近一次司龄确认时间',
  `seniority_confirmed_by` bigint(20) DEFAULT NULL COMMENT '最近一次司龄确认人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_emp_no` (`emp_no`),
  UNIQUE KEY `uk_employee_source_offer` (`source_offer_id`),
  KEY `idx_emp_org` (`org_id`),
  KEY `idx_emp_account` (`account_id`),
  KEY `idx_emp_deleted` (`deleted`),
  KEY `idx_emp_status` (`status`),
  KEY `idx_emp_id_card` (`id_card`),
  KEY `idx_emp_source` (`source`),
  KEY `idx_org_code` (`org_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工档案';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_employee_seniority_record` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `effective_date` date NOT NULL COMMENT '核定生效日',
  `seniority_start_date` date NOT NULL COMMENT '司龄起算日（本单位）',
  `first_work_date` date NOT NULL COMMENT '首次参加工作日期（含前司）',
  `prior_years` decimal(4,1) NOT NULL DEFAULT '0.0' COMMENT '前司累计年限（社保核定）',
  `total_years` decimal(4,1) NOT NULL DEFAULT '0.0' COMMENT '累计工龄（用于年假档位）',
  `source` varchar(16) NOT NULL DEFAULT 'MANUAL' COMMENT 'SOCIAL_SECURITY社保核定/MANUAL手工/FIRST_HIRE入职默认',
  `proof_file_id` bigint(20) DEFAULT NULL COMMENT '社保/离职证明附件ID',
  `remark` varchar(255) DEFAULT '',
  `confirmed_by` bigint(20) DEFAULT NULL COMMENT '核定人账号ID',
  `confirmed_at` datetime DEFAULT NULL,
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_seniority_emp` (`employee_id`,`effective_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工司龄核定记录（含前司工龄）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_employee_seniority_segment` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `record_id` bigint(20) DEFAULT NULL COMMENT '所属司龄核定记录ID',
  `company` varchar(128) DEFAULT '' COMMENT '单位名称（选填）',
  `start_date` date NOT NULL COMMENT '该段工作开始日期',
  `end_date` date NOT NULL COMMENT '该段工作结束日期',
  `proof_file_id` bigint(20) NOT NULL COMMENT '该段工作证明附件ID',
  `proof_file_name` varchar(255) DEFAULT '' COMMENT '证明附件原始文件名',
  `remark` varchar(255) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_seniority_seg_emp` (`employee_id`,`start_date`),
  KEY `idx_seniority_seg_record` (`record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工司龄工作段';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_handover_item` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `apply_id` bigint(20) NOT NULL COMMENT '所属离职/减员申请ID',
  `employee_id` bigint(20) DEFAULT NULL COMMENT '所属员工ID（被交接的离职/减员员工）',
  `seq` int(11) NOT NULL DEFAULT '1' COMMENT '排序号，按提交时的顺序',
  `content` varchar(255) NOT NULL COMMENT '交接内容（一项一条）',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0待确认 1已确认',
  `confirmer_account_id` bigint(20) DEFAULT NULL COMMENT '确认人账户ID（= 交接人）',
  `confirmed_at` datetime DEFAULT NULL COMMENT '确认时间',
  `note` varchar(255) DEFAULT '' COMMENT '确认备注 / 遗留问题',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_handover_apply` (`apply_id`),
  KEY `idx_handover_status` (`status`),
  KEY `idx_handover_emp` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='离职/减员的工作交接项目（交接人逐项确认）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_import_task` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `type` varchar(32) NOT NULL DEFAULT 'EMPLOYEE' COMMENT '导入类型：EMPLOYEE员工批量导入',
  `file_id` bigint(20) NOT NULL COMMENT '原始 xlsx 附件ID（ehr_attachment，biz_type=IMPORT）',
  `file_name` varchar(255) DEFAULT '' COMMENT '原始文件名',
  `status` varchar(16) NOT NULL DEFAULT 'PREVIEW' COMMENT '状态：PREVIEW待确认/IMPORTING导入中/DONE已完成/FAILED失败',
  `total` int(11) NOT NULL DEFAULT '0' COMMENT '解析到的数据总行数',
  `valid_count` int(11) NOT NULL DEFAULT '0' COMMENT '预览校验通过行数',
  `invalid_count` int(11) NOT NULL DEFAULT '0' COMMENT '预览校验失败行数',
  `success` int(11) NOT NULL DEFAULT '0' COMMENT '确认导入成功行数',
  `failed` int(11) NOT NULL DEFAULT '0' COMMENT '确认导入失败行数',
  `error_file_id` bigint(20) DEFAULT NULL COMMENT '错误明细 xlsx 附件ID',
  `created_by` bigint(20) DEFAULT NULL COMMENT '创建人统一账号ID',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_import_task_creator` (`created_by`),
  KEY `idx_import_task_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='批量导入任务（上传预览→确认入库两段式）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_interview` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `candidate_id` bigint(20) NOT NULL COMMENT '候选人ID',
  `job_id` bigint(20) DEFAULT NULL COMMENT '招聘职位ID',
  `interview_no` varchar(32) NOT NULL DEFAULT '' COMMENT '面试单号：IV-yyyyMMdd-6位流水',
  `round_no` int(11) NOT NULL DEFAULT '1' COMMENT '第几轮面试，从 1 开始',
  `interviewer_id` bigint(20) NOT NULL COMMENT '面试官员工档案ID',
  `interviewer_account_id` bigint(20) DEFAULT NULL COMMENT '面试官统一账号ID（为空表示未开户，不发待办）',
  `interviewer_name` varchar(64) NOT NULL DEFAULT '' COMMENT '面试官姓名快照',
  `scheduled_at` datetime NOT NULL COMMENT '约定面试时间',
  `method` varchar(16) NOT NULL DEFAULT 'ONSITE' COMMENT 'ONSITE现场/VIDEO视频/PHONE电话',
  `location` varchar(255) DEFAULT '' COMMENT '面试地点或会议链接',
  `status` varchar(16) NOT NULL DEFAULT 'SCHEDULED' COMMENT 'SCHEDULED待面试/DONE已反馈/CANCELED已取消',
  `score` int(11) DEFAULT NULL COMMENT '评分 1-5',
  `feedback` varchar(1000) DEFAULT '' COMMENT '面试反馈',
  `feedback_at` datetime DEFAULT NULL COMMENT '反馈提交时间',
  `round_result` varchar(16) DEFAULT NULL COMMENT 'HR 对该轮判定：PASS通过/FAIL未通过，同轮所有行同步',
  `decided_at` datetime DEFAULT NULL COMMENT '判定时间',
  `decided_by` bigint(20) DEFAULT NULL COMMENT '判定人统一账号ID',
  `remark` varchar(255) DEFAULT '' COMMENT '备注/取消原因',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_interview_no` (`interview_no`),
  KEY `idx_interview_candidate` (`candidate_id`,`round_no`),
  KEY `idx_interview_interviewer` (`interviewer_account_id`,`status`),
  KEY `idx_interview_schedule` (`scheduled_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='招聘面试轮次与面试官反馈';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_job_lock` (
  `job_name` varchar(64) NOT NULL COMMENT '任务名，如probation-reminder-daily',
  `locked_until` datetime NOT NULL COMMENT '锁到期时间，过期后可被其它实例抢占',
  `locked_by` varchar(64) DEFAULT '' COMMENT '持有锁的实例标识',
  PRIMARY KEY (`job_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='定时任务锁';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_job_post` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `job_no` varchar(32) NOT NULL COMMENT '职位编号（对外展示，如 JOB-2026-001）',
  `title` varchar(128) NOT NULL COMMENT '职位名称',
  `org_id` bigint(20) DEFAULT NULL COMMENT '用人部门（组织节点ID）',
  `job_type` varchar(16) NOT NULL DEFAULT 'FULL_TIME' COMMENT 'FULL_TIME全职/INTERN实习/PART_TIME兼职',
  `work_city` varchar(64) DEFAULT '' COMMENT '工作城市',
  `headcount` int(11) NOT NULL DEFAULT '1' COMMENT '招聘人数',
  `salary_min` decimal(12,2) DEFAULT NULL COMMENT '薪资下限（元/月）',
  `salary_max` decimal(12,2) DEFAULT NULL COMMENT '薪资上限（元/月）',
  `education_req` varchar(32) DEFAULT '' COMMENT '学历要求',
  `experience_req` varchar(32) DEFAULT '' COMMENT '经验要求',
  `description` text COMMENT '职位描述（纯文本）',
  `requirement` text COMMENT '任职要求（纯文本）',
  `tags` varchar(255) DEFAULT '' COMMENT '标签，英文逗号分隔',
  `status` varchar(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT草稿/PUBLISHED已发布/CLOSED已关闭',
  `publish_at` datetime DEFAULT NULL COMMENT '发布时间',
  `close_at` date DEFAULT NULL COMMENT '截止日期（空=长期）',
  `sort_no` int(11) NOT NULL DEFAULT '0' COMMENT '排序，越大越靠前',
  `owner_id` bigint(20) DEFAULT NULL COMMENT '招聘负责人统一账号ID',
  `created_by` bigint(20) DEFAULT NULL COMMENT '创建人统一账号ID',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_job_no` (`job_no`),
  KEY `idx_job_status` (`status`,`close_at`),
  KEY `idx_job_org` (`org_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对外招聘职位';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leader_change` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `org_id` bigint(20) NOT NULL COMMENT '组织节点ID',
  `org_name` varchar(128) DEFAULT '' COMMENT '组织名称快照',
  `org_path` varchar(512) DEFAULT '' COMMENT '组织全路径快照',
  `org_type` varchar(32) DEFAULT '' COMMENT '组织类型快照 GROUP/COMPANY/DEPARTMENT/PROJECT/SUB_PROJECT',
  `change_type` varchar(16) NOT NULL DEFAULT 'CHANGE' COMMENT 'SET 首次设置 / CHANGE 更换 / CLEAR 清除',
  `old_leader_id` bigint(20) DEFAULT NULL COMMENT '原负责人员工ID（首次设置为空）',
  `old_leader_name` varchar(64) DEFAULT '' COMMENT '原负责人姓名快照',
  `new_leader_id` bigint(20) DEFAULT NULL COMMENT '新负责人员工ID（清除时为空）',
  `new_leader_name` varchar(64) DEFAULT '' COMMENT '新负责人姓名快照',
  `new_leader_emp_no` varchar(32) DEFAULT '' COMMENT '新负责人工号快照',
  `new_leader_position` varchar(128) DEFAULT '' COMMENT '新负责人职位快照',
  `reason` varchar(500) NOT NULL DEFAULT '' COMMENT '变更原因（必填）',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0审批中 1已生效 2已驳回 3已撤销',
  `applicant_account_id` bigint(20) DEFAULT NULL COMMENT '发起人账号ID',
  `applicant_name` varchar(64) DEFAULT '' COMMENT '发起人姓名快照',
  `approval_instance_id` bigint(20) DEFAULT NULL COMMENT '审批中心实例ID',
  `effective_at` datetime DEFAULT NULL COMMENT '生效时间（审批通过 / 直接生效的时刻）',
  `remark` varchar(255) DEFAULT '' COMMENT '备注：驳回原因、发起失败说明等',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_lc_org` (`org_id`,`created_at`),
  KEY `idx_lc_status` (`status`),
  KEY `idx_lc_instance` (`approval_instance_id`),
  KEY `idx_lc_new_leader` (`new_leader_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门负责人变更记录（含首次设置/更换/清除，兼作变更审批单据）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leave` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '申请人（员工档案ID）',
  `account_id` bigint(20) NOT NULL COMMENT '申请人账户ID（网关可信头）',
  `applicant_name` varchar(64) NOT NULL COMMENT '申请人姓名快照',
  `leave_type` varchar(16) NOT NULL COMMENT 'ANNUAL/SICK/PERSONAL/MARRIAGE/MATERNITY/OTHER',
  `start_date` date NOT NULL COMMENT '开始日期',
  `end_date` date NOT NULL COMMENT '结束日期',
  `start_period` char(2) NOT NULL DEFAULT 'AM' COMMENT '开始半天 AM/PM',
  `end_period` char(2) NOT NULL DEFAULT 'PM' COMMENT '结束半天 AM/PM',
  `start_time` char(5) DEFAULT NULL COMMENT '开始时间 HH:mm（精确到半小时）',
  `end_time` char(5) DEFAULT NULL COMMENT '结束时间 HH:mm（精确到半小时）',
  `day_mode` varchar(16) NOT NULL DEFAULT 'NATURAL' COMMENT 'NATURAL/WORKDAY',
  `days` decimal(6,2) NOT NULL COMMENT '请假天数（8 小时/天，半小时折算 0.06 天）',
  `reason` varchar(500) NOT NULL COMMENT '请假事由',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0待审批 1已通过 2已驳回 3已撤销',
  `return_date` date DEFAULT NULL COMMENT '实际返岗日期',
  `delegate_account_id` bigint(20) DEFAULT NULL COMMENT '审批转办接收人账户ID（负责人请假时必填）',
  `delegate_name` varchar(64) DEFAULT '' COMMENT '审批转办人姓名快照',
  `approver_account_id` bigint(20) DEFAULT NULL COMMENT '审批人账户ID',
  `approver_name` varchar(64) DEFAULT '' COMMENT '审批人',
  `approve_note` varchar(255) DEFAULT '' COMMENT '审批意见',
  `approved_at` datetime DEFAULT NULL COMMENT '审批时间',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `approval_instance_id` bigint(20) DEFAULT NULL COMMENT '请假审批实例ID',
  `attachment_id` bigint(20) DEFAULT NULL COMMENT '证明材料附件ID',
  `leave_no` varchar(32) DEFAULT NULL COMMENT '请假单号（配置中心规则生成）',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_leave_no` (`leave_no`),
  KEY `idx_leave_status` (`status`),
  KEY `idx_leave_account` (`account_id`),
  KEY `idx_leave_employee` (`employee_id`),
  KEY `idx_leave_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='请假申请';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leave_attachment` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `leave_id` bigint(20) NOT NULL COMMENT '请假单ID',
  `attachment_id` bigint(20) NOT NULL COMMENT '附件ID（ehr_attachment，biz_type=LEAVE）',
  `file_name` varchar(255) NOT NULL DEFAULT '' COMMENT '文件名快照',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_leave_attachment` (`leave_id`,`attachment_id`),
  KEY `idx_leave_attach_leave` (`leave_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='请假证明材料（一单多附件）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leave_carryover_waiver` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `year` int(11) NOT NULL COMMENT '结转额度所在年度（在该年12月签署放弃）',
  `quota_id` bigint(20) NOT NULL COMMENT '当年年假额度ID',
  `waive_days` decimal(6,2) NOT NULL COMMENT '放弃的结转剩余天数',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_waiver_emp_year` (`employee_id`,`year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='结转年假自动放弃签署记录';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leave_quota` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `leave_type` varchar(32) NOT NULL COMMENT 'ANNUAL/COMPENSATORY/SICK...',
  `year` int(11) NOT NULL COMMENT '年度',
  `period_start` date NOT NULL COMMENT '额度周期起始日（自然年为当年1月1日）',
  `period_end` date NOT NULL COMMENT '额度周期截止日（自然年为当年12月31日）',
  `period_no` int(11) NOT NULL DEFAULT '1' COMMENT '周期序号，续期递增',
  `total_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '总额度',
  `used_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '已使用',
  `frozen_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '审批中冻结',
  `carryover_in` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '上期结转进来',
  `carryover_out` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '结转到下期',
  `carryover_used` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '结转部分已消耗（冻结+已用中归属上年结转的量，消耗优先扣结转）',
  `carryover_expire_at` date DEFAULT NULL COMMENT '结转额度失效日',
  `source` varchar(16) NOT NULL DEFAULT 'MANUAL' COMMENT '来源 AUTO自然年生成/MANUAL手工/CARRYOVER结转',
  `calc_detail` varchar(500) DEFAULT '' COMMENT '生成依据快照（工龄/档位/折算）',
  `version` int(11) NOT NULL DEFAULT '0' COMMENT '乐观锁',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_quota_emp_type_year` (`employee_id`,`leave_type`,`year`),
  UNIQUE KEY `uk_quota_emp_type_period` (`employee_id`,`leave_type`,`period_start`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工假期额度';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leave_quota_adjust` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `quota_id` bigint(20) NOT NULL COMMENT '额度记录ID',
  `employee_id` bigint(20) NOT NULL,
  `leave_type` varchar(32) NOT NULL,
  `year` int(11) NOT NULL,
  `delta` decimal(6,2) NOT NULL COMMENT '调整增量，可为负',
  `reason` varchar(255) NOT NULL,
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0待审批 1已通过 2已驳回 3已撤销',
  `approval_instance_id` bigint(20) DEFAULT NULL,
  `operator_id` bigint(20) DEFAULT NULL COMMENT '发起人账号',
  `operator_name` varchar(64) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `adjust_no` varchar(32) DEFAULT NULL COMMENT '额度调整单号（配置中心规则生成）',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_adjust_no` (`adjust_no`),
  KEY `idx_quota_adjust_emp` (`employee_id`),
  KEY `idx_quota_adjust_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='假期额度调整申请';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leave_quota_log` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `quota_id` bigint(20) NOT NULL,
  `employee_id` bigint(20) NOT NULL,
  `leave_id` bigint(20) DEFAULT NULL COMMENT '关联请假单',
  `biz_key` varchar(96) NOT NULL COMMENT '幂等键，如 LEAVE:123:DEDUCT',
  `action` varchar(16) NOT NULL COMMENT 'FREEZE/DEDUCT/RELEASE/ADJUST/SETTLE',
  `days` decimal(6,2) NOT NULL,
  `before_available` decimal(6,2) NOT NULL,
  `after_available` decimal(6,2) NOT NULL,
  `operator_id` bigint(20) DEFAULT NULL,
  `remark` varchar(255) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_quota_log_bizkey` (`biz_key`),
  KEY `idx_quota_log_quota` (`quota_id`),
  KEY `idx_quota_log_emp` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='额度流水';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_leave_type_rule` (
  `leave_type` varchar(16) NOT NULL COMMENT '与字典编码一致',
  `enabled` tinyint(4) NOT NULL DEFAULT '1',
  `quota_required` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否占用假期额度',
  `default_quota_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '年度默认额度（首次自动建额度用）',
  `attachment_required` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否必须上传证明',
  `proof_types` varchar(128) NOT NULL DEFAULT '' COMMENT '允许的证明文件类型，如 pdf,jpg,png；空=不限',
  `proof_min_hours` decimal(4,1) NOT NULL DEFAULT '0.0' COMMENT '达到多少小时才强制证明（0=所有时长都要）',
  `proof_hint` varchar(255) NOT NULL DEFAULT '' COMMENT '证明上传提示（员工手册口径）',
  `min_days` decimal(5,3) NOT NULL DEFAULT '0.125',
  `max_days_per_request` decimal(5,1) NOT NULL DEFAULT '30.0',
  `min_notice_days` int(11) NOT NULL DEFAULT '0' COMMENT '需提前几天申请',
  `allow_past_days` int(11) NOT NULL DEFAULT '0' COMMENT '允许补请的天数',
  `need_delegate` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否必须指定转办人',
  `one_time_only` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否只能一次性休完（婚假、产假/陪产假等）',
  `sort_no` int(11) NOT NULL DEFAULT '0',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`leave_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='请假类型规则';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_offer` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `candidate_id` bigint(20) NOT NULL COMMENT '候选人ID',
  `job_id` bigint(20) DEFAULT NULL COMMENT '关联招聘职位ID',
  `position` varchar(64) NOT NULL COMMENT '录用职位',
  `salary` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '月薪（元）',
  `expected_onboard_date` date DEFAULT NULL COMMENT '预计入职日期',
  `org_id` bigint(20) NOT NULL COMMENT '录用部门（组织节点ID）',
  `status` varchar(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT草稿/APPROVING审批中/APPROVED审批通过待确认/CONFIRMED已确认/DECLINED候选人放弃/REJECTED已驳回或已撤销',
  `confirmed_at` datetime DEFAULT NULL COMMENT 'HR 线下确认/放弃时间',
  `confirmed_by` bigint(20) DEFAULT NULL COMMENT '确认操作人统一账号ID',
  `employee_id` bigint(20) DEFAULT NULL COMMENT '办理入职后生成的待入职档案ID',
  `remark` varchar(255) DEFAULT '' COMMENT '备注/撤销原因',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `offer_no` varchar(32) DEFAULT NULL COMMENT 'Offer 单号（配置中心规则生成）',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_offer_no` (`offer_no`),
  KEY `idx_offer_candidate` (`candidate_id`),
  KEY `idx_offer_status` (`status`),
  KEY `idx_offer_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='录用Offer（审批通过后自动生成待入职档案）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_org_node` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `parent_id` bigint(20) DEFAULT NULL COMMENT '上级节点；集团为 NULL',
  `type` varchar(16) NOT NULL COMMENT 'GROUP/COMPANY/DEPARTMENT/PROJECT/SUB_PROJECT',
  `code` varchar(64) DEFAULT '' COMMENT '组织编码：新增时按层级自动生成（XC0001 / XC00010001 / XC000100010001 ...），创建后不可改',
  `name` varchar(128) NOT NULL COMMENT '节点名称',
  `short_name` varchar(64) DEFAULT NULL COMMENT '组织简称',
  `leader` varchar(64) DEFAULT '' COMMENT '负责人（展示名，可与下面的人关联字段并存）',
  `leader_employee_id` bigint(20) DEFAULT NULL COMMENT '负责人（关联 ehr_employee.id，审批流据此找人）',
  `phone` varchar(32) DEFAULT '' COMMENT '联系电话',
  `email` varchar(128) DEFAULT NULL COMMENT '部门公用邮箱',
  `address` varchar(255) DEFAULT NULL COMMENT '办公地点',
  `city` varchar(64) DEFAULT NULL COMMENT '所在城市（字典 ehr.job_city）；二级单位配置，下级部门按直属二级单位继承',
  `headcount` int(11) DEFAULT NULL COMMENT '编制人数',
  `cost_center` varchar(64) DEFAULT NULL COMMENT '成本中心',
  `establish_date` date DEFAULT NULL COMMENT '成立日期',
  `sort` int(11) NOT NULL DEFAULT '0' COMMENT '同级排序，小的在前',
  `status` tinyint(4) NOT NULL DEFAULT '1' COMMENT '1启用 2停用',
  `depth` int(11) NOT NULL DEFAULT '1' COMMENT '层级深度，集团=1',
  `path` varchar(500) NOT NULL DEFAULT '' COMMENT '祖先ID链，如 1/2/3（含自身）',
  `remark` varchar(255) DEFAULT '' COMMENT '备注',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `leader_approval_instance_id` bigint(20) DEFAULT NULL COMMENT '负责人变更审批实例ID',
  PRIMARY KEY (`id`),
  KEY `idx_org_parent` (`parent_id`),
  KEY `idx_org_type` (`type`),
  KEY `idx_org_path` (`path`),
  KEY `idx_org_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='组织架构节点';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_overtime` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `account_id` bigint(20) DEFAULT NULL COMMENT '申请人统一账号ID',
  `work_date` date NOT NULL COMMENT '加班日期',
  `start_time` time DEFAULT NULL COMMENT '加班开始时间',
  `end_time` time DEFAULT NULL COMMENT '加班结束时间',
  `hours` decimal(6,2) NOT NULL COMMENT '加班时长（小时）',
  `type` varchar(16) NOT NULL DEFAULT 'NORMAL' COMMENT '加班类型：NORMAL工作日/HOLIDAY节假日/RESTDAY休息日',
  `reason` varchar(255) DEFAULT '' COMMENT '加班事由',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '状态：0待审批/1已通过/2已驳回/3已撤销',
  `settle_status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '调休结算：0未结算/1已结算',
  `effective_hours` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '审批通过后计入调休的有效小时数',
  `settled_at` datetime DEFAULT NULL COMMENT '结算为调休额度的时间',
  `calc_detail` varchar(500) DEFAULT '' COMMENT '核算快照：规则/日类型/比例/扣减',
  `approve_note` varchar(255) DEFAULT '' COMMENT '审批意见',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  `overtime_no` varchar(32) DEFAULT NULL COMMENT '加班单号（配置中心规则生成）',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_overtime_no` (`overtime_no`),
  KEY `idx_overtime_emp_date` (`employee_id`,`work_date`),
  KEY `idx_overtime_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='加班申请（审批通过后按小时折算调休额度）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_probation_notice_log` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '试用期员工ID',
  `notice_date` date NOT NULL COMMENT '消息发送日期（每天一条）',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_probation_notice_day` (`employee_id`,`notice_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='试用期到期站内消息发送去重（T-3起每天一条直到转正）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_regularize_apply` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `apply_no` varchar(64) NOT NULL DEFAULT '' COMMENT '申请单号',
  `employee_name` varchar(64) DEFAULT '' COMMENT '姓名快照',
  `org_id` bigint(20) DEFAULT NULL COMMENT '提交时所在组织ID',
  `org_name` varchar(128) DEFAULT '' COMMENT '组织名快照',
  `org_path` varchar(255) DEFAULT '' COMMENT '组织全路径快照（集团 / 子公司 / 部门）',
  `position` varchar(128) DEFAULT '' COMMENT '职位快照',
  `hire_date` date DEFAULT NULL COMMENT '入职日期快照',
  `probation_months` tinyint(4) DEFAULT NULL COMMENT '试用期月数快照（免试用为 0）',
  `expected_regularize_date` date DEFAULT NULL COMMENT '预计转正日期快照',
  `regularize_date` date DEFAULT NULL COMMENT '申请转正日期',
  `self_review` varchar(500) DEFAULT '' COMMENT '试用期工作自评',
  `work_summary` varchar(1000) DEFAULT '' COMMENT '试用期工作业绩与成果',
  `reason` varchar(500) DEFAULT '' COMMENT '转正申请理由',
  `next_plan` varchar(1000) DEFAULT '' COMMENT '转正后的工作目标与计划',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '9草稿 0审批中 1已通过 2已驳回 3已撤销',
  `applicant_account_id` bigint(20) DEFAULT NULL COMMENT '提交人账号ID',
  `applicant_name` varchar(64) DEFAULT '' COMMENT '提交人姓名快照',
  `approval_instance_id` bigint(20) DEFAULT NULL COMMENT '审批中心实例ID',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  KEY `idx_regularize_emp` (`employee_id`,`status`),
  KEY `idx_regularize_status` (`status`),
  KEY `idx_regularize_applicant` (`applicant_account_id`),
  KEY `idx_regularize_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='转正申请';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_rehire_apply` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工档案ID',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `employee_name` varchar(64) DEFAULT '' COMMENT '姓名快照',
  `org_id` bigint(20) DEFAULT NULL COMMENT '提交时所在组织',
  `org_name` varchar(128) DEFAULT '' COMMENT '组织名快照',
  `resign_date` date DEFAULT NULL COMMENT '原离职日期',
  `rehire_date` date DEFAULT NULL COMMENT '拟复职日期',
  `reason` varchar(255) DEFAULT '' COMMENT '复职原因',
  `enable_account` tinyint(4) NOT NULL DEFAULT '1' COMMENT '复职时是否启用统一账号',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0审批中 1已通过 2已驳回 3已撤销',
  `applicant_account_id` bigint(20) DEFAULT NULL COMMENT '提交人账号ID',
  `applicant_name` varchar(64) DEFAULT '' COMMENT '提交人姓名',
  `approval_instance_id` bigint(20) DEFAULT NULL COMMENT '审批中心实例ID',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  KEY `idx_rehire_emp` (`employee_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='复职申请';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_reminder` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '被提醒的员工ID',
  `receiver_id` bigint(20) NOT NULL COMMENT '接收人统一账号ID',
  `type` varchar(32) NOT NULL COMMENT '提醒类型：PROBATION_DUE试用期/CONTRACT_DUE合同',
  `biz_id` bigint(20) DEFAULT NULL COMMENT '业务ID：员工ID或合同ID',
  `trigger_date` date NOT NULL COMMENT '触发节点日期（如转正到期日）',
  `title` varchar(128) NOT NULL COMMENT '提醒标题',
  `content` varchar(512) DEFAULT '' COMMENT '提醒正文',
  `read_flag` tinyint(4) NOT NULL DEFAULT '0' COMMENT '是否已读：0未读 1已读',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_reminder_once` (`employee_id`,`type`,`trigger_date`,`receiver_id`),
  KEY `idx_reminder_receiver` (`receiver_id`,`read_flag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='到期提醒（同一员工+节点+接收人只生成一次）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_resign_apply` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '被办理人（员工档案ID）',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `apply_no` varchar(64) NOT NULL DEFAULT '' COMMENT '申请单号',
  `employee_name` varchar(64) NOT NULL COMMENT '姓名快照',
  `org_id` bigint(20) DEFAULT NULL COMMENT '所属组织ID快照',
  `org_name` varchar(128) DEFAULT '' COMMENT '所属组织名快照',
  `source` varchar(16) NOT NULL COMMENT 'SELF 员工申请 / HR 减员',
  `applicant_account_id` bigint(20) NOT NULL COMMENT '提交人账户ID',
  `applicant_name` varchar(64) DEFAULT '' COMMENT '提交人',
  `resign_date` date DEFAULT NULL COMMENT '拟离职日期',
  `reason` varchar(255) DEFAULT '' COMMENT '离职原因 / 减员原因',
  `handover` varchar(255) DEFAULT '' COMMENT '工作交接说明（备注，明细在 ehr_handover_item）',
  `handover_employee_id` bigint(20) DEFAULT NULL COMMENT '交接人员工ID',
  `handover_account_id` bigint(20) DEFAULT NULL COMMENT '交接人账户ID（登录后确认交接项）',
  `handover_name` varchar(64) DEFAULT '' COMMENT '交接人姓名快照',
  `handover_status` tinyint(4) NOT NULL DEFAULT '2' COMMENT '0待交接 1交接已全部确认 2无需交接',
  `handover_confirmed_at` datetime DEFAULT NULL COMMENT '交接完成时间',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '9草稿 0待审批 1已通过 2已驳回 3已撤销',
  `approver_account_id` bigint(20) DEFAULT NULL COMMENT '审批人账户ID（提交时按组织负责人快照）',
  `approver_name` varchar(64) DEFAULT '' COMMENT '审批人',
  `approver_org_name` varchar(128) DEFAULT '' COMMENT '审批人所在节点（如「西安分公司」，用于说明为什么是上级审批）',
  `approve_note` varchar(255) DEFAULT '' COMMENT '审批意见',
  `approved_at` datetime DEFAULT NULL COMMENT '审批时间',
  `hr_approver_account_id` bigint(20) DEFAULT NULL COMMENT '第二级审批人：集团人力资源中心负责人账户ID',
  `hr_approver_name` varchar(64) DEFAULT NULL COMMENT '第二级审批人姓名快照',
  `hr_approve_note` varchar(500) DEFAULT NULL COMMENT '第二级审批意见',
  `hr_approved_at` datetime DEFAULT NULL COMMENT '第二级审批时间',
  `prev_status` tinyint(4) DEFAULT NULL COMMENT '提交前员工状态（30试用/40在职），驳回或撤销时还原用',
  `deleted` tinyint(4) NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `approval_instance_id` bigint(20) DEFAULT NULL COMMENT '离职/减员审批实例ID',
  `org_code` varchar(32) DEFAULT NULL COMMENT '数据权限组织编码',
  PRIMARY KEY (`id`),
  KEY `idx_resign_status` (`status`),
  KEY `idx_resign_employee` (`employee_id`),
  KEY `idx_resign_approver` (`approver_account_id`),
  KEY `idx_resign_applicant` (`applicant_account_id`),
  KEY `idx_resign_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='离职/减员申请（部门负责人审批）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_work_calendar` (
  `work_date` date NOT NULL COMMENT '日期',
  `is_workday` tinyint(4) NOT NULL DEFAULT '1' COMMENT '1工作日 0休息日/法定节假日',
  `holiday_name` varchar(64) DEFAULT '' COMMENT '节假日名称',
  PRIMARY KEY (`work_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作日历（未配置的日期按周末规则判断）';
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_work_calendar_year` (
  `cal_year` int(4) NOT NULL COMMENT '日历年份',
  `applied_at` datetime DEFAULT NULL COMMENT '一键更新执行时间',
  `applied_by` varchar(64) DEFAULT '' COMMENT '执行人账号名',
  PRIMARY KEY (`cal_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作日历年度更新记录';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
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
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / INACTIVE（在职生命周期）',
  `approval_status` varchar(16) NOT NULL DEFAULT 'DRAFT' COMMENT '审批状态 DRAFT/APPROVING/EFFECTIVE/REJECTED',
  `applicant_id` bigint(20) DEFAULT NULL COMMENT '制单人账号ID',
  `applicant_name` varchar(64) DEFAULT '' COMMENT '制单人姓名',
  `change_remark` varchar(255) DEFAULT '' COMMENT '变更事由',
  `pending_json` text COMMENT '待生效变更快照JSON：审批通过后覆盖正式列',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_archive_employee` (`employee_id`, `deleted`),
  KEY `idx_archive_org` (`org_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工薪资档案（HR录入，含工资卡快照）';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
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
  `finance_error` varchar(500) DEFAULT '' COMMENT '财务处理失败原因',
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
  KEY `idx_payroll_status` (`status`),
  KEY `idx_payroll_finance` (`status`, `finance_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='薪资核算单';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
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
  `bonus` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '薪资异动-奖励类合计',
  `adjustment` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '薪资异动-调整合计（扣回为负）',
  `change_remark` varchar(500) NOT NULL DEFAULT '' COMMENT '异动事由摘要',
  `gross` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '应发合计',
  `social` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '社保扣款',
  `social_detail` varchar(500) NOT NULL DEFAULT '' COMMENT '社保分项说明',
  `tax` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '个税扣款',
  `other_deduct` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '其他扣款',
  `attendance_deduct` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '考勤缺勤扣款（固定工资/应出勤天数/640*缺勤分钟）',
  `should_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '月度考勤-应出勤天数',
  `actual_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '月度考勤-实际出勤天数',
  `leave_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '月度考勤-请假天数',
  `absent_days` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '月度考勤-缺勤天数',
  `absent_minutes` int(11) NOT NULL DEFAULT '0' COMMENT '月度考勤-缺勤分钟数（按日结果精确汇总）',
  `late_minutes` int(11) NOT NULL DEFAULT '0' COMMENT '月度考勤-迟到分钟数',
  `overtime_hours` decimal(6,2) NOT NULL DEFAULT '0.00' COMMENT '月度考勤-加班小时数',
  `attendance_confirmed` tinyint(4) NOT NULL DEFAULT '0' COMMENT '月度考勤是否已确认：0未确认/1已确认',
  `net` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '实发',
  `bank_account` varchar(64) DEFAULT '' COMMENT '工资卡号快照',
  `bank_name` varchar(64) DEFAULT '' COMMENT '开户行快照',
  `payment_status` varchar(16) NOT NULL DEFAULT 'NONE' COMMENT 'NONE / PENDING / PAID / FAILED',
  `confirm_status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / CONFIRMED / AUTO_CONFIRMED',
  `confirmed_at` datetime DEFAULT NULL COMMENT '确认时间（含自动确认）',
  `confirm_notice_at` datetime DEFAULT NULL COMMENT '确认待办发送时间',
  `confirm_remark` varchar(500) NOT NULL DEFAULT '' COMMENT '员工确认备注/异议说明',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_item_payroll` (`payroll_id`),
  KEY `idx_item_employee` (`employee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='薪资核算明细（每人一行）';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_salary_change` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `employee_id` bigint(20) NOT NULL COMMENT '员工ID',
  `emp_no` varchar(32) DEFAULT '' COMMENT '工号快照',
  `name` varchar(64) DEFAULT '' COMMENT '姓名快照',
  `org_code` varchar(64) DEFAULT '' COMMENT '组织编码快照',
  `period` varchar(7) NOT NULL COMMENT '归属核算月份 yyyy-MM',
  `type` varchar(16) NOT NULL COMMENT 'BONUS/AWARD/REISSUE/DEDUCT',
  `reason` varchar(300) NOT NULL COMMENT '事由',
  `amount` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '金额（扣回核算时取负）',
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
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE IF NOT EXISTS `ehr_social_config` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `city` varchar(64) NOT NULL COMMENT '参保城市（必填）',
  `org_code` varchar(64) DEFAULT NULL COMMENT '部门组织编码（可选，NULL=全市通用）',
  `org_name` varchar(128) DEFAULT '' COMMENT '部门名称快照',
  `base` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '社保/公积金申报基数',
  `pension_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '养老个人比例',
  `medical_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '医疗个人比例',
  `unemployment_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '失业个人比例',
  `injury_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '工伤个人比例',
  `maternity_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '生育个人比例',
  `housing_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '住房公积金个人比例',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / INACTIVE',
  `remark` varchar(500) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_social_city_dept` (`city`, `org_code`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='社保配置：城市必填、部门可选';

-- 市场薪资基准：城市 + 岗位分位值，供薪资档案定薪参考（251）
CREATE TABLE IF NOT EXISTS `ehr_salary_market` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `city` varchar(64) NOT NULL COMMENT '基准档位：北京/上海/深圳/成都/全国',
  `position_key` varchar(100) NOT NULL COMMENT '标准岗位，通用兜底为 *',
  `position_alias` varchar(255) DEFAULT '' COMMENT '岗位别名，逗号分隔',
  `job_family` varchar(32) DEFAULT '' COMMENT 'TECH/PRODUCT/FUNCTION/OPERATION/MANUAL',
  `p25` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '25分位月薪（元）',
  `p50` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '50分位月薪（元），推荐取此档',
  `p75` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '75分位月薪（元）',
  `effective_from` varchar(7) NOT NULL DEFAULT '2026-10' COMMENT '生效年月 yyyy-MM',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/INACTIVE',
  `remark` varchar(500) DEFAULT '',
  `deleted` tinyint(4) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_city_position_eff` (`city`, `position_key`, `effective_from`),
  KEY `idx_status_city` (`status`, `city`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='市场薪资基准：城市+岗位分位值，供薪资档案定薪参考';
/*!40101 SET character_set_client = @saved_cs_client */;
