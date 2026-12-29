-- 316-ai-init.sql
-- AI 助手（北极星智）：polaris-ai :9019 独立库、SSO 应用与权限树、默认配置
-- 幂等：CREATE DATABASE/TABLE IF NOT EXISTS + INSERT IGNORE + 备份权限树
-- 生产执行：AI_SQL_INIT_MODE=never，必须手工执行本脚本；中文 SQL 用 --default-character-set=utf8mb4
-- 安全：ai_model_config.key_env 只保存环境变量名，不保存明文密钥；部署时从环境变量注入 HUNYUAN_API_KEY。

CREATE DATABASE IF NOT EXISTS `polaris_ai` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `polaris_ai`;

-- ============================================================ 模型注册表 ============================================================
CREATE TABLE IF NOT EXISTS `ai_model_config` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `model_key` varchar(64) NOT NULL COMMENT '模型唯一键，如 hy4-flash',
  `name` varchar(100) NOT NULL COMMENT '展示名称',
  `provider` varchar(64) NOT NULL DEFAULT '' COMMENT '服务商',
  `protocol` varchar(32) NOT NULL DEFAULT 'OPENAI_COMPATIBLE' COMMENT 'OPENAI_COMPATIBLE / HUNYUAN_NATIVE',
  `model_id` varchar(100) NOT NULL COMMENT 'API model 参数',
  `base_url` varchar(255) NOT NULL DEFAULT '' COMMENT 'API 基址',
  `key_env` varchar(64) NOT NULL DEFAULT '' COMMENT '环境变量名，不存明文',
  `is_default` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否默认模型',
  `priority` int(11) NOT NULL DEFAULT 10 COMMENT '故障转移优先级，数字越小越优先',
  `scenes` varchar(255) NOT NULL DEFAULT '' COMMENT '使用场景，逗号分隔',
  `temperature` decimal(3,2) NOT NULL DEFAULT 0.20,
  `max_input_tokens` int(11) NOT NULL DEFAULT 4000,
  `timeout_ms` int(11) NOT NULL DEFAULT 30000,
  `concurrency` int(11) NOT NULL DEFAULT 5,
  `input_price` decimal(10,4) NOT NULL DEFAULT 0 COMMENT '输入单价（元/百万token）',
  `output_price` decimal(10,4) NOT NULL DEFAULT 0 COMMENT '输出单价（元/百万token）',
  `enabled` tinyint(1) NOT NULL DEFAULT 1,
  `health` varchar(32) NOT NULL DEFAULT '未检测' COMMENT '可用 / 未配置 Key / 已停用 / 未检测',
  `last_check_at` datetime DEFAULT NULL,
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（数据权限）',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_model_key` (`model_key`,`deleted`),
  KEY `idx_ai_model_enabled` (`enabled`,`priority`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 模型注册表';

-- ============================================================ 知识源配置 ============================================================
CREATE TABLE IF NOT EXISTS `ai_source_config` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `source_key` varchar(32) NOT NULL COMMENT 'wiki / cms / policy / summary',
  `name` varchar(100) NOT NULL,
  `origin` varchar(255) NOT NULL DEFAULT '' COMMENT '数据来源说明',
  `freq` varchar(64) NOT NULL DEFAULT '' COMMENT '展示用频率文案',
  `cron` varchar(64) NOT NULL DEFAULT '' COMMENT '定时表达式（6 位 Spring cron）',
  `chunk_count` int(11) NOT NULL DEFAULT 0,
  `last_sync_at` datetime DEFAULT NULL,
  `last_cursor` varchar(64) NOT NULL DEFAULT '' COMMENT '增量水位',
  `enabled` tinyint(1) NOT NULL DEFAULT 1,
  `state` varchar(32) NOT NULL DEFAULT '已启用' COMMENT '已启用 / 只读',
  `note` varchar(500) NOT NULL DEFAULT '' COMMENT '口径说明',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_source_key` (`source_key`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 知识源配置与同步水位';

-- ============================================================ 知识切片 ============================================================
CREATE TABLE IF NOT EXISTS `ai_knowledge_chunk` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `source_key` varchar(32) NOT NULL COMMENT '来源键',
  `source_id` varchar(64) NOT NULL COMMENT '原文 ID',
  `title` varchar(255) NOT NULL DEFAULT '',
  `location` varchar(100) NOT NULL DEFAULT '' COMMENT '页码/章节/位置',
  `content` text NOT NULL COMMENT '切片正文',
  `acl_tags` varchar(255) NOT NULL DEFAULT '全员可见' COMMENT '权限标签',
  `visibility` varchar(32) NOT NULL DEFAULT 'PUBLIC' COMMENT 'PUBLIC / ORG',
  `acl_org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（硬过滤）',
  `specified_orgs` varchar(500) NOT NULL DEFAULT '' COMMENT '指定可见组织编码列表',
  `chars` int(11) NOT NULL DEFAULT 0,
  `source_updated_at` datetime DEFAULT NULL COMMENT '原文更新时间',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_chunk_src` (`source_key`,`source_id`,`location`,`deleted`),
  KEY `idx_ai_chunk_acl` (`visibility`,`acl_org_code`,`deleted`),
  KEY `idx_ai_chunk_source` (`source_key`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 知识切片（含权限标签）';

-- ============================================================ 制度文件登记（PDF/DOCX 解析后入库，供制度源同步） ============================================================
CREATE TABLE IF NOT EXISTS `ai_policy_document` (
  `id` bigint(20) NOT NULL,
  `doc_no` varchar(64) NOT NULL DEFAULT '' COMMENT '原文编号',
  `title` varchar(255) NOT NULL,
  `location` varchar(100) NOT NULL DEFAULT '' COMMENT '页码/章节',
  `content` longtext NOT NULL COMMENT '解析后正文',
  `file_ids` varchar(500) NOT NULL DEFAULT '' COMMENT '统一文件服务 file_id（不落本地磁盘）',
  `visibility` varchar(32) NOT NULL DEFAULT 'PUBLIC' COMMENT 'PUBLIC / ORG',
  `specified_orgs` varchar(500) NOT NULL DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_policy_doc` (`doc_no`,`location`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='制度文件解析结果（供知识源同步）';

-- ============================================================ 同步日志 ============================================================
CREATE TABLE IF NOT EXISTS `ai_sync_log` (
  `id` bigint(20) NOT NULL,
  `source_key` varchar(32) NOT NULL,
  `trigger_type` varchar(16) NOT NULL COMMENT 'SCHEDULE / MANUAL',
  `status` varchar(16) NOT NULL COMMENT 'RUNNING / SUCCESS / FAILED',
  `added` int(11) NOT NULL DEFAULT 0,
  `removed` int(11) NOT NULL DEFAULT 0,
  `message` varchar(500) NOT NULL DEFAULT '',
  `started_at` datetime NOT NULL,
  `finished_at` datetime DEFAULT NULL,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_ai_sync_log` (`source_key`,`started_at`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 知识同步日志';

-- ============================================================ 单据模板 ============================================================
CREATE TABLE IF NOT EXISTS `ai_doc_template` (
  `id` bigint(20) NOT NULL,
  `tpl_key` varchar(64) NOT NULL COMMENT '模板键，如 leave / overtime / expense',
  `label` varchar(100) NOT NULL COMMENT '模板名称',
  `app` varchar(64) NOT NULL DEFAULT '' COMMENT '所属应用',
  `form_system` varchar(100) NOT NULL DEFAULT '' COMMENT '带入的业务系统',
  `form_route` varchar(255) NOT NULL DEFAULT '' COMMENT '表单路由',
  `form_title` varchar(100) NOT NULL DEFAULT '' COMMENT '表单标题',
  `target` varchar(64) NOT NULL DEFAULT '' COMMENT '目标单据编码',
  `keywords` varchar(500) NOT NULL DEFAULT '' COMMENT '触发关键词，逗号分隔',
  `fields_schema` text NOT NULL COMMENT '抽取字段 JSON 数组',
  `checks` text NOT NULL COMMENT '核对提示 JSON 数组',
  `enabled` tinyint(1) NOT NULL DEFAULT 1,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_tpl_key` (`tpl_key`,`deleted`),
  KEY `idx_ai_tpl_enabled` (`enabled`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 可配置单据模板';

-- ============================================================ 使用记录 ============================================================
CREATE TABLE IF NOT EXISTS `ai_usage_log` (
  `id` bigint(20) NOT NULL,
  `account_id` varchar(64) NOT NULL DEFAULT '' COMMENT '账号ID（String）',
  `username` varchar(64) NOT NULL DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `model_key` varchar(64) NOT NULL DEFAULT '',
  `question` varchar(500) NOT NULL DEFAULT '' COMMENT '提问文本（脱敏）',
  `sources` varchar(255) NOT NULL DEFAULT '' COMMENT '命中来源',
  `input_tokens` int(11) NOT NULL DEFAULT 0,
  `output_tokens` int(11) NOT NULL DEFAULT 0,
  `cost` decimal(10,4) NOT NULL DEFAULT 0 COMMENT '估算费用（元）',
  `state` varchar(32) NOT NULL DEFAULT '成功' COMMENT '成功 / 无权限命中 / 限流 / 失败',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_ai_usage_account_time` (`account_id`,`created_at`,`deleted`),
  KEY `idx_ai_usage_time` (`created_at`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 使用记录（不记录回答全文）';

-- ============================================================ 会话历史 ============================================================
CREATE TABLE IF NOT EXISTS `ai_conversation` (
  `id` bigint(20) NOT NULL,
  `account_id` varchar(64) NOT NULL DEFAULT '' COMMENT '账号ID（String）',
  `username` varchar(64) NOT NULL DEFAULT '',
  `title` varchar(200) NOT NULL DEFAULT '新对话',
  `messages_json` longtext COMMENT '会话消息 JSON（最多 200 条）',
  `message_count` int(11) NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_ai_conv_account_time` (`account_id`,`deleted`,`updated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 助手会话历史（按账号隔离）';

-- ============================================================ 默认模型与知识源 ============================================================
INSERT IGNORE INTO `ai_model_config`
  (`id`,`model_key`,`name`,`provider`,`protocol`,`model_id`,`base_url`,`key_env`,`is_default`,`priority`,`scenes`,`temperature`,`max_input_tokens`,`timeout_ms`,`concurrency`,`input_price`,`output_price`,`enabled`,`health`,`org_code`,`created_at`,`updated_at`,`deleted`)
VALUES
  (2026122300000000001,'hy4-flash','混元 Hy4 flash','腾讯混元 Hy','OPENAI_COMPATIBLE','hy4-flash','https://tokenhub.tencentmaas.com/v1','HUNYUAN_API_KEY',1,1,'问答,填单',0.20,4000,30000,5,0.5000,2.0000,1,'未检测','',NOW(),NOW(),0),
  (2026122300000000002,'hy4-standard','混元 Hy4 standard','腾讯混元 Hy','OPENAI_COMPATIBLE','hy4','https://tokenhub.tencentmaas.com/v1','HUNYUAN_API_KEY',0,2,'复杂问答',0.30,8000,45000,5,6.0000,18.0000,0,'未检测','',NOW(),NOW(),0),
  (2026122300000000003,'deepseek-flash','DeepSeek flash','DeepSeek','OPENAI_COMPATIBLE','deepseek-chat','https://api.deepseek.com/v1','DEEPSEEK_API_KEY',0,3,'问答',0.20,4000,45000,3,1.0000,2.0000,0,'未检测','',NOW(),NOW(),0);

INSERT IGNORE INTO `ai_source_config`
  (`id`,`source_key`,`name`,`origin`,`freq`,`cron`,`chunk_count`,`enabled`,`state`,`note`,`org_code`,`created_at`,`updated_at`,`deleted`)
VALUES
  (2026122300000000101,'wiki','wiki 知识库','polaris_wiki.wiki_article','增量 · 30 分钟','0 0/30 * * * ?',0,1,'已启用','按 visibility / specified_orgs / org_code 打权限标签','',NOW(),NOW(),0),
  (2026122300000000102,'cms','CMS 内容','cms.cms_article','增量 · 30 分钟','0 5/30 * * * ?',0,1,'已启用','仅已发布、已过审、deleted=0 的正文','',NOW(),NOW(),0),
  (2026122300000000103,'policy','制度文件','PDF / DOCX 解析','每日 08:00','0 0 8 * * ?',0,1,'已启用','按页/章节切片，引用保留页码与原文 ID','',NOW(),NOW(),0),
  (2026122300000000104,'summary','业务库只读摘要','白名单视图','每日 06:00','0 0 6 * * ?',0,1,'只读','仅导字段口径与统计规则，不导人员明细','',NOW(),NOW(),0);

-- ============================================================ 默认单据模板（与设计稿 8 类一致，可在页面增删改启停） ============================================================
INSERT IGNORE INTO `ai_doc_template`
  (`id`,`tpl_key`,`label`,`app`,`form_system`,`form_route`,`form_title`,`target`,`keywords`,`fields_schema`,`checks`,`enabled`,`org_code`,`created_at`,`updated_at`,`deleted`)
VALUES
  (2026122300000000201,'leave','请假单','EHR','EHR · 考勤与休假','https://polaris-ehr.laimengchao.site/leaves?aiDraft=leave','请假申请单','ai-form-preview:leave','请假,年假,事假,病假,婚假,调休',
   '[{"label":"请假类型","type":"select","fieldKey":"leaveType","options":["年假","事假","病假","婚假","调休","产假","陪产假"],"required":true},{"label":"请假日期","type":"daterange","fieldKey":"range","required":true},{"label":"开始时间","type":"time","fieldKey":"startTime","required":true},{"label":"结束时间","type":"time","fieldKey":"endTime","required":true},{"label":"请假事由","type":"textarea","fieldKey":"reason","required":true}]',
   '["年假余额由 EHR 实时校验","起止日期含周末时按工作日历重算天数","提交与审批仍走原有请假流程"]',1,'',NOW(),NOW(),0),
  (2026122300000000202,'overtime','加班单','EHR','EHR · 考勤管理','https://polaris-ehr.laimengchao.site/attendance?tab=overtime&aiDraft=overtime','加班申请单','ai-form-preview:overtime','加班,值守,补休',
   '[{"label":"加班日期","type":"date","fieldKey":"workDate","required":true},{"label":"开始时间","type":"time","fieldKey":"startTime","required":true},{"label":"结束时间","type":"time","fieldKey":"endTime","required":true},{"label":"加班事由","type":"textarea","fieldKey":"reason","required":true}]',
   '["是否工作日由考勤规则判定","时长由后端重算，不采信模型算术","提交与审批仍走原有加班流程"]',1,'',NOW(),NOW(),0),
  (2026122300000000203,'expense','报销单','财务中心','财务中心 · 费用报销','https://polaris-finance.laimengchao.site/expense?aiDraft=expense','费用报销单','ai-form-preview:expense','报销,费用,差旅费,交通费,发票',
   '[{"label":"报销类型","type":"select","fieldKey":"expenseType","required":true},{"label":"金额","type":"number","fieldKey":"amount","required":true},{"label":"费用事由","type":"textarea","fieldKey":"reason","required":true},{"label":"发票类型","type":"text","fieldKey":"invoiceType"},{"label":"税率","type":"text","fieldKey":"taxRate"}]',
   '["费用标准与科目由财务服务校验","发票附件必须由用户上传","提交与审批仍走原有报销流程"]',1,'',NOW(),NOW(),0),
  (2026122300000000204,'patch','补卡单','EHR','EHR · 考勤管理','/ehr/patch','考勤补卡申请单','ai-form-preview:patch','补卡,忘打卡,漏打卡,缺卡',
   '[{"label":"补卡日期","required":true},{"label":"补卡时间","required":true},{"label":"打卡类型","required":true},{"label":"补卡原因","required":true}]',
   '["当月补卡次数上限由 EHR 校验","与排班/考勤规则冲突时由后端拦截","提交与审批仍走原有补卡流程"]',1,'',NOW(),NOW(),0),
  (2026122300000000205,'regularize','转正申请','EHR','EHR · 员工关系','/ehr/regularize','转正申请单','ai-form-preview:regularize','转正,试用期',
   '[{"label":"转正日期","required":true},{"label":"岗位","required":true},{"label":"试用期总结","required":true},{"label":"附件","note":"AI 不生成附件"}]',
   '["入职日期与试用期天数由 EHR 校验","附件由用户自行上传","提交与审批仍走原有转正流程"]',1,'',NOW(),NOW(),0),
  (2026122300000000206,'meeting','会议室预定','会议管理','会议管理 · 会议室','/meeting/booking','会议室预定单','ai-form-preview:meeting','会议室,预定,订会议室,会务',
   '[{"label":"会议室","required":true},{"label":"开始时间","required":true},{"label":"结束时间","required":true},{"label":"会议主题","required":true}]',
   '["时段冲突由会议服务实时校验","参会人由用户在表单中勾选","提交仍走原有预定流程"]',1,'',NOW(),NOW(),0),
  (2026122300000000207,'ticket','服务工单','服务台','服务台 · 工单池','/service/tickets','服务工单','ai-form-preview:ticket','工单,报修,IT 支持,服务单',
   '[{"label":"工单类型","required":true},{"label":"标题","required":true},{"label":"问题描述","required":true},{"label":"紧急程度","required":true}]',
   '["工单分类与处理人由服务台规则分派","截图附件由用户自行上传","提交仍走原有工单流程"]',1,'',NOW(),NOW(),0),
  (2026122300000000208,'purchase','采购申请','资产中心','资产管理 · 采购','/asset/purchase','采购申请单','ai-form-preview:purchase','采购,申购,购置',
   '[{"label":"采购物品","required":true},{"label":"数量","required":true},{"label":"预算金额","required":true},{"label":"采购事由","required":true}]',
   '["预算科目与额度由财务/资产服务校验","金额不由模型采信，以后端核算为准","提交与审批仍走原有采购流程"]',0,'',NOW(),NOW(),0);

-- 幂等同步已存在模板：字段类型与跳转地址对齐原业务表单
UPDATE `ai_doc_template` SET
  `form_route`='https://polaris-ehr.laimengchao.site/leaves?aiDraft=leave',
  `fields_schema`='[{"label":"请假类型","type":"select","fieldKey":"leaveType","options":["年假","事假","病假","婚假","调休","产假","陪产假"],"required":true},{"label":"请假日期","type":"daterange","fieldKey":"range","required":true},{"label":"开始时间","type":"time","fieldKey":"startTime","required":true},{"label":"结束时间","type":"time","fieldKey":"endTime","required":true},{"label":"请假事由","type":"textarea","fieldKey":"reason","required":true}]'
WHERE `tpl_key`='leave' AND `deleted`=0;
UPDATE `ai_doc_template` SET
  `form_route`='https://polaris-ehr.laimengchao.site/attendance?tab=overtime&aiDraft=overtime',
  `fields_schema`='[{"label":"加班日期","type":"date","fieldKey":"workDate","required":true},{"label":"开始时间","type":"time","fieldKey":"startTime","required":true},{"label":"结束时间","type":"time","fieldKey":"endTime","required":true},{"label":"加班事由","type":"textarea","fieldKey":"reason","required":true}]'
WHERE `tpl_key`='overtime' AND `deleted`=0;
UPDATE `ai_doc_template` SET
  `form_route`='https://polaris-finance.laimengchao.site/expense?aiDraft=expense',
  `fields_schema`='[{"label":"报销类型","type":"select","fieldKey":"expenseType","required":true},{"label":"金额","type":"number","fieldKey":"amount","required":true},{"label":"费用事由","type":"textarea","fieldKey":"reason","required":true},{"label":"发票类型","type":"text","fieldKey":"invoiceType"},{"label":"税率","type":"text","fieldKey":"taxRate"}]'
WHERE `tpl_key`='expense' AND `deleted`=0;

-- ============================================================ SSO 应用 ============================================================
-- app_secret 占位符由部署脚本替换；也可在 SSO 管理端重新生成后同步注入 SSO_AI_APP_SECRET
INSERT IGNORE INTO `sso_ms`.`sso_application`
  (`id`,`code`,`name`,`app_type`,`base_url`,`app_secret`,`icon`,`remark`,`status`,`sort`,`created_at`,`updated_at`,`deleted`,`redirect_uri`)
VALUES
  (2026122300000000506,'ai','北极星智·AI 助手','MANAGEMENT','https://polaris-ai.laimengchao.site','__SET_SSO_AI_APP_SECRET__','/icons/ai.svg','AI 助手：知识问答、单据草稿预填、多模型与知识源配置',1,16,NOW(),NOW(),0,'https://polaris-ai.laimengchao.site/callback');

UPDATE `sso_ms`.`sso_application`
   SET `name`='北极星智·AI 助手', `base_url`='https://polaris-ai.laimengchao.site',
       `redirect_uri`='https://polaris-ai.laimengchao.site/callback', `updated_at`=NOW()
 WHERE `code`='ai' AND `deleted`=0;

-- ============================================================ 权限树 ============================================================
CREATE TABLE IF NOT EXISTS `sso_ms`.`bak_316_sso_permission` LIKE `sso_ms`.`sso_permission`;
INSERT IGNORE INTO `sso_ms`.`bak_316_sso_permission`
  SELECT * FROM `sso_ms`.`sso_permission` WHERE `app_code`='ai';

INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES
  (2026122300000003101,'ai:overview:view','概览',1,0,0,'AI 概览',NOW(),NOW(),0,'ai'),
  (2026122300000003102,'ai:model:view','模型配置',1,0,1,'模型注册与路由查看',NOW(),NOW(),0,'ai'),
  (2026122300000003103,'ai:source:view','知识源管理',1,0,2,'知识源与切片查看',NOW(),NOW(),0,'ai'),
  (2026122300000003104,'ai:template:view','单据模板',1,0,3,'单据模板查看',NOW(),NOW(),0,'ai'),
  (2026122300000003105,'ai:usage:view','使用记录',1,0,4,'使用记录查看',NOW(),NOW(),0,'ai'),
  (2026122300000003201,'ai:model:edit','模型配置编辑',2,2026122300000003102,0,'新增/编辑/测试模型',NOW(),NOW(),0,'ai'),
  (2026122300000003202,'ai:source:edit','知识源同步与编辑',2,2026122300000003103,0,'启停与手动同步知识源',NOW(),NOW(),0,'ai'),
  (2026122300000003203,'ai:template:edit','单据模板编辑',2,2026122300000003104,0,'新增/编辑/启停单据模板',NOW(),NOW(),0,'ai');

-- ============================================================ 角色与授权 ============================================================
INSERT IGNORE INTO `sso_ms`.`sso_role` (`id`,`code`,`app_code`,`name`,`remark`,`created_at`,`updated_at`,`deleted`)
VALUES
  (2026122300000004101,'AI_ADMIN','ai','AI 管理员','AI 模型/知识源/单据模板与用量管理',NOW(),NOW(),0),
  (2026122300000004102,'AI_USER','ai','AI 用户','查看 AI 概览与配置（只读）',NOW(),NOW(),0);

-- 超管与 AI 管理员：全部 AI 权限
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='ai' AND p.`deleted`=0
WHERE r.`code` IN ('SUPER_ADMIN','AI_ADMIN') AND r.`deleted`=0;

-- AI 用户：只读权限
INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='ai' AND p.`deleted`=0
  AND p.`code` IN ('ai:overview:view','ai:model:view','ai:source:view','ai:template:view','ai:usage:view')
WHERE r.`code`='AI_USER' AND r.`deleted`=0;

-- 全员开通 ai 应用访问（员工侧悬浮助手集成在各应用，AI 页面本身仍按角色权限控制）
INSERT IGNORE INTO `sso_ms`.`sso_account_app` (`account_id`,`app_id`)
SELECT a.`id`, app.`id` FROM `sso_ms`.`sso_account` a
CROSS JOIN `sso_ms`.`sso_application` app
WHERE app.`code`='ai' AND app.`deleted`=0 AND a.`deleted`=0;

SELECT '316 ai init done' AS result;
