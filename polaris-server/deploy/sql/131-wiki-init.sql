-- =============================================================================
-- 131 - 知识库域（北极星卷）初始化：wiki 库 + SSO 应用/权限/角色 + settings 配置 + 审批配置
-- 幂等：全部 CREATE TABLE IF NOT EXISTS / INSERT IGNORE / 按 code 更新的幂等语句。
-- 生产执行：sql.init.mode=never，必须手工执行本脚本；中文 SQL 请用 --default-character-set=utf8mb4。
-- =============================================================================

CREATE DATABASE IF NOT EXISTS `polaris_wiki` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `polaris_wiki`;

CREATE TABLE IF NOT EXISTS `wiki_article` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `no` varchar(32) NOT NULL COMMENT 'KB-yyyy-XXXXXX（settings 单号规则）',
  `title` varchar(200) NOT NULL COMMENT '标题',
  `summary` varchar(500) NOT NULL DEFAULT '' COMMENT '摘要',
  `content` longtext COMMENT '富文本/Markdown 正文快照',
  `content_type` varchar(20) NOT NULL DEFAULT 'RICH_TEXT' COMMENT 'RICH_TEXT/MARKDOWN/PDF/EXCEL/PPT/WORD',
  `file_ids` varchar(1000) NOT NULL DEFAULT '' COMMENT '文件 service_id，逗号分隔',
  `category` varchar(50) NOT NULL DEFAULT '' COMMENT 'settings 字典 wiki.article.category',
  `tags` varchar(500) NOT NULL DEFAULT '' COMMENT '逗号分隔标签',
  `visibility` varchar(20) NOT NULL DEFAULT 'PUBLIC' COMMENT 'PUBLIC/ORG/SPECIFIED',
  `specified_orgs` varchar(1000) NOT NULL DEFAULT '' COMMENT '指定组织 org_code 列表',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（数据权限）',
  `space_name` varchar(100) NOT NULL DEFAULT '' COMMENT '归属空间名称',
  `owner_dept` varchar(100) NOT NULL DEFAULT '' COMMENT '申请人部门（审批负责人解析）',
  `author_id` varchar(64) NOT NULL DEFAULT '' COMMENT '作者账号ID（String口径）',
  `author_name` varchar(64) NOT NULL DEFAULT '' COMMENT '作者名称',
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING/PUBLISHED/ARCHIVED',
  `dir_id` bigint(20) DEFAULT NULL COMMENT '公开知识目录ID；授权知识为空',
  `view_count` int(11) NOT NULL DEFAULT 0 COMMENT '浏览量',
  `like_count` int(11) NOT NULL DEFAULT 0 COMMENT '点赞数',
  `favorite_count` int(11) NOT NULL DEFAULT 0 COMMENT '收藏数',
  `version` int(11) NOT NULL DEFAULT 1 COMMENT '版本号',
  `top_flag` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否置顶',
  `published_at` datetime DEFAULT NULL COMMENT '发布时间',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_article_no` (`no`,`deleted`),
  KEY `idx_wiki_article_org` (`org_code`,`deleted`),
  KEY `idx_wiki_article_dir` (`dir_id`,`deleted`),
  KEY `idx_wiki_article_status` (`status`,`visibility`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识条目';

CREATE TABLE IF NOT EXISTS `wiki_dir` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `parent_id` bigint(20) DEFAULT NULL COMMENT '父目录ID；根节点为 NULL',
  `name` varchar(100) NOT NULL COMMENT '目录名称',
  `creator_id` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人账号ID，仅创建人可删',
  `creator_name` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人名称',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '创建时数据范围根（不用于公开知识过滤）',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_dir_parent` (`parent_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公开知识自建目录';

CREATE TABLE IF NOT EXISTS `wiki_template` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `name` varchar(100) NOT NULL COMMENT '模板名称',
  `category` varchar(50) NOT NULL COMMENT '适用分类',
  `fields_json` text COMMENT '字段骨架数组JSON',
  `used_count` int(11) NOT NULL DEFAULT 0 COMMENT '使用次数',
  `enabled` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  `owner_name` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `description` varchar(500) NOT NULL DEFAULT '' COMMENT '说明',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（预留）',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_template_name` (`name`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识模板';

CREATE TABLE IF NOT EXISTS `wiki_article_version` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `article_id` bigint(20) NOT NULL COMMENT 'wiki_article.id',
  `version` int(11) NOT NULL COMMENT '版本号',
  `content_snapshot` longtext COMMENT '正文快照',
  `summary_snapshot` varchar(500) NOT NULL DEFAULT '' COMMENT '摘要快照',
  `editor_name` varchar(64) NOT NULL DEFAULT '' COMMENT '编辑人',
  `change_note` varchar(500) NOT NULL DEFAULT '' COMMENT '变更说明',
  `source` varchar(20) NOT NULL DEFAULT 'MANUAL' COMMENT 'CREATE/MANUAL/APPROVAL',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（随主表）',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_version_article` (`article_id`,`version`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识版本快照';

CREATE TABLE IF NOT EXISTS `wiki_topic` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `no` varchar(32) NOT NULL COMMENT 'ZT-yyyy-XXXXXX（settings 单号规则）',
  `name` varchar(100) NOT NULL COMMENT '专题名称',
  `description` varchar(500) NOT NULL DEFAULT '' COMMENT '专题说明',
  `owner_name` varchar(64) NOT NULL DEFAULT '' COMMENT '维护人',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（预留）',
  `article_count` int(11) NOT NULL DEFAULT 0 COMMENT '文章数',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_topic_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='专题专辑（P1）';

CREATE TABLE IF NOT EXISTS `wiki_topic_article` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `topic_id` bigint(20) NOT NULL COMMENT 'wiki_topic.id',
  `article_id` bigint(20) NOT NULL COMMENT 'wiki_article.id',
  `sort` int(11) NOT NULL DEFAULT 0 COMMENT '排序',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（随文章）',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_topic_article` (`topic_id`,`sort`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='专题文章关联（P1）';

CREATE TABLE IF NOT EXISTS `wiki_comment` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `article_id` bigint(20) NOT NULL COMMENT 'wiki_article.id',
  `author_name` varchar(64) NOT NULL DEFAULT '' COMMENT '评论人',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（随文章）',
  `content` varchar(1000) NOT NULL COMMENT '评论内容',
  `likes` int(11) NOT NULL DEFAULT 0 COMMENT '点赞数',
  `status` varchar(20) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/HIDDEN',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_comment_article` (`article_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识评论（P1）';

CREATE TABLE IF NOT EXISTS `wiki_favorite` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `article_id` bigint(20) NOT NULL COMMENT 'wiki_article.id',
  `account_id` bigint(20) NOT NULL COMMENT '账号ID',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（随文章）',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_favorite` (`article_id`,`account_id`,`deleted`),
  KEY `idx_wiki_favorite_account` (`account_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识收藏（P1）';

CREATE TABLE IF NOT EXISTS `wiki_like` (
  `id` bigint(20) NOT NULL COMMENT '雪花ID',
  `article_id` bigint(20) NOT NULL COMMENT 'wiki_article.id',
  `account_id` bigint(20) NOT NULL COMMENT '账号ID',
  `org_code` varchar(64) NOT NULL DEFAULT '' COMMENT '归属组织（随文章）',
  `created_at` datetime NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_like` (`article_id`,`account_id`,`deleted`),
  KEY `idx_wiki_like_account` (`account_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点赞（P1）';

-- ================= SSO 应用 / 权限树 / 角色授权 =================
INSERT IGNORE INTO `sso_ms`.`sso_application`
  (`id`,`code`,`name`,`app_type`,`base_url`,`app_secret`,`icon`,`remark`,`status`,`sort`,`created_at`,`updated_at`,`deleted`,`redirect_uri`)
VALUES
  (2026120100000000503,'wiki','北极星卷·知识库','MANAGEMENT','https://polaris-wiki.laimengchao.site','__SET_SSO_WIKI_APP_SECRET__','/icons/wiki.svg','知识库域独立应用：公开知识/授权知识/目录/模板/统计',1,13,NOW(),NOW(),0,'https://polaris-wiki.laimengchao.site/callback');

INSERT IGNORE INTO `sso_ms`.`sso_permission`
  (`id`,`code`,`name`,`type`,`parent_id`,`sort`,`remark`,`created_at`,`updated_at`,`deleted`,`app_code`)
VALUES
  (2026120100000002001,'wiki:overview:view','知识工作台',1,0,0,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002002,'wiki:browse:list','知识浏览',1,0,1,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002003,'wiki:article:list','知识管理',1,0,2,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002004,'wiki:template:list','知识模板',1,0,3,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002005,'wiki:topic:list','专题专辑',1,0,4,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002006,'wiki:favorite:list','我的收藏',1,0,5,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002007,'wiki:stats:list','统计报表',1,0,6,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002008,'wiki:browse:download','下载附件',2,0,1,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002009,'wiki:article:create','新建知识',2,0,1,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002010,'wiki:article:edit','编辑知识',2,0,2,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002011,'wiki:article:submit','提交审批',2,0,3,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002012,'wiki:article:delete','删除知识',2,0,4,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002013,'wiki:article:attachment:upload','上传知识附件',2,0,5,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002014,'wiki:dir:edit','维护公开目录',2,0,6,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002015,'wiki:template:edit','维护知识模板',2,0,1,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002016,'wiki:topic:edit','维护专题',2,0,1,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002017,'wiki:favorite:edit','收藏/点赞',2,0,1,'',NOW(),NOW(),0,'wiki'),
  (2026120100000002018,'wiki:audit:export','导出审计日志',2,0,1,'',NOW(),NOW(),0,'wiki');

UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='wiki:browse:list' AND m.`app_code`='wiki' AND m.`deleted`=0 SET p.`parent_id`=m.`id` WHERE p.`app_code`='wiki' AND p.`code`='wiki:browse:download' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='wiki:article:list' AND m.`app_code`='wiki' AND m.`deleted`=0 SET p.`parent_id`=m.`id` WHERE p.`app_code`='wiki' AND p.`code` IN ('wiki:article:create','wiki:article:edit','wiki:article:submit','wiki:article:delete','wiki:article:attachment:upload','wiki:dir:edit') AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='wiki:template:list' AND m.`app_code`='wiki' AND m.`deleted`=0 SET p.`parent_id`=m.`id` WHERE p.`app_code`='wiki' AND p.`code`='wiki:template:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='wiki:topic:list' AND m.`app_code`='wiki' AND m.`deleted`=0 SET p.`parent_id`=m.`id` WHERE p.`app_code`='wiki' AND p.`code`='wiki:topic:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='wiki:favorite:list' AND m.`app_code`='wiki' AND m.`deleted`=0 SET p.`parent_id`=m.`id` WHERE p.`app_code`='wiki' AND p.`code`='wiki:favorite:edit' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);
UPDATE `sso_ms`.`sso_permission` p JOIN `sso_ms`.`sso_permission` m ON m.`code`='wiki:stats:list' AND m.`app_code`='wiki' AND m.`deleted`=0 SET p.`parent_id`=m.`id` WHERE p.`app_code`='wiki' AND p.`code`='wiki:audit:export' AND (p.`parent_id`=0 OR p.`parent_id` IS NULL);

INSERT IGNORE INTO `sso_ms`.`sso_role` (`id`,`code`,`app_code`,`name`,`remark`,`created_at`,`updated_at`,`deleted`) VALUES
  (2026120100000000611,'WIKI_ADMIN','wiki','知识库管理员','知识库全量菜单与按钮',NOW(),NOW(),0),
  (2026120100000000612,'WIKI_USER','wiki','知识库用户','浏览、草稿维护、收藏与统计只读',NOW(),NOW(),0);

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='wiki' AND p.`deleted`=0
WHERE r.`code`='WIKI_ADMIN' AND r.`deleted`=0;

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='wiki' AND p.`deleted`=0
WHERE r.`code`='WIKI_USER' AND r.`deleted`=0
  AND p.`code` IN ('wiki:overview:view','wiki:browse:list','wiki:article:list','wiki:template:list','wiki:topic:list','wiki:favorite:list','wiki:stats:list',
                   'wiki:browse:download','wiki:article:create','wiki:article:edit','wiki:article:submit','wiki:article:delete','wiki:article:attachment:upload','wiki:dir:edit','wiki:favorite:edit');

INSERT IGNORE INTO `sso_ms`.`sso_role_permission` (`role_id`,`permission_id`)
SELECT r.`id`, p.`id` FROM `sso_ms`.`sso_role` r
JOIN `sso_ms`.`sso_permission` p ON p.`app_code`='wiki' AND p.`deleted`=0
WHERE r.`code`='SUPER_ADMIN' AND r.`deleted`=0;

INSERT IGNORE INTO `sso_ms`.`sso_account_app` (`account_id`,`app_id`)
SELECT a.`id`, ap.`id` FROM `sso_ms`.`sso_account` a
JOIN `sso_ms`.`sso_application` ap ON ap.`code`='wiki' AND ap.`deleted`=0
WHERE a.`deleted`=0
  AND (a.`username` IN ('yanshi','wanghaoran') OR a.`id` BETWEEN 2700000000000040001 AND 2700000000000040012);

INSERT IGNORE INTO `sso_ms`.`sso_account_role` (`account_id`,`role_id`)
SELECT a.`id`, r.`id` FROM `sso_ms`.`sso_account` a
JOIN `sso_ms`.`sso_role` r ON r.`code`='WIKI_ADMIN' AND r.`deleted`=0
WHERE a.`deleted`=0 AND a.`username` IN ('yanshi','wanghaoran');

-- ================= settings 配置种子 =================
INSERT IGNORE INTO `settings`.`cfg_code_rule` (`id`, `app_code`, `table_name`, `prefix`, `separator_char`, `seq_length`, `pad_zero`, `reset_monthly`, `start_no`, `date_format`, `expr_format`, `last_no`, `last_period`, `deleted`, `created_at`, `updated_at`) VALUES (11601,'wiki','wiki_article','KB','-',6,1,0,1,'yyyy','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_code_rule` (`id`, `app_code`, `table_name`, `prefix`, `separator_char`, `seq_length`, `pad_zero`, `reset_monthly`, `start_no`, `date_format`, `expr_format`, `last_no`, `last_period`, `deleted`, `created_at`, `updated_at`) VALUES (11602,'wiki','wiki_topic','ZT','-',6,1,0,1,'yyyy','{prefix}-{date}-{seq}',0,'',0,NOW(),NOW());

INSERT IGNORE INTO `settings`.`cfg_embed_point` (`id`, `code`, `app_code`, `module`, `name`, `value`, `built_in`, `sort`, `deleted`, `created_at`, `updated_at`) VALUES (2026120100000000030,'wiki.publish.approval-amount','wiki','知识库','知识发布审批升级线','100000',1,1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_embed_point` (`id`, `code`, `app_code`, `module`, `name`, `value`, `built_in`, `sort`, `deleted`, `created_at`, `updated_at`) VALUES (2026120100000000031,'wiki.comment.enabled','wiki','知识库','知识评论开启','true',1,2,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_embed_point` (`id`, `code`, `app_code`, `module`, `name`, `value`, `built_in`, `sort`, `deleted`, `created_at`, `updated_at`) VALUES (2026120100000000032,'wiki.audit.log-keep','wiki','知识库','知识审计日志保留天数','180',1,3,0,NOW(),NOW());

INSERT IGNORE INTO `settings`.`cfg_dict_type` (`id`, `code`, `name`, `app_code`, `remark`, `built_in`, `status`, `deleted`, `created_at`, `updated_at`) VALUES (11701,'wiki.article.category','知识分类','wiki','',1,1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_type` (`id`, `code`, `name`, `app_code`, `remark`, `built_in`, `status`, `deleted`, `created_at`, `updated_at`) VALUES (11702,'wiki.article.status','知识状态','wiki','',1,1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_type` (`id`, `code`, `name`, `app_code`, `remark`, `built_in`, `status`, `deleted`, `created_at`, `updated_at`) VALUES (11703,'wiki.article.visibility','可见范围','wiki','',1,1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510001,'wiki.article.category','GENERAL','通用知识',1,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510002,'wiki.article.category','POLICY','制度规范',2,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510003,'wiki.article.category','TECH','技术文档',3,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510004,'wiki.article.status','DRAFT','草稿',1,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510005,'wiki.article.status','PENDING','审批中',2,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510006,'wiki.article.status','PUBLISHED','已发布',3,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510007,'wiki.article.status','ARCHIVED','已下线',4,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510008,'wiki.article.visibility','PUBLIC','公开知识',1,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510009,'wiki.article.visibility','ORG','本组织及下级',2,1,'',1,0,NOW(),NOW());
INSERT IGNORE INTO `settings`.`cfg_dict_item` (`id`, `type_code`, `value`, `label`, `sort`, `status`, `remark`, `built_in`, `deleted`, `created_at`, `updated_at`) VALUES (1510010,'wiki.article.visibility','SPECIFIED','指定组织',3,1,'',1,0,NOW(),NOW());

-- 文件策略：与 file-service data.sql 同 ID，业务表只存 file_id，预览走签名 URL
INSERT IGNORE INTO `polaris_file`.`file_storage_policy`
  (`id`,`biz_type`,`biz_name`,`max_size_mb`,`allowed_ext`,`default_visibility`,`force_private`,`enabled`,`remark`,`created_at`)
VALUES
  (9200000000000000010,'wiki_attachment','知识库附件',50,'jpg,jpeg,png,gif,webp,pdf,doc,docx,xls,xlsx,ppt,pptx,md,txt,zip','PRIVATE',1,1,'富文本插图与 PDF/Excel/PPT/Word 知识附件；业务表只存 file_id',NOW());

-- ================= 审批场景 / 模板 / 页面配置（表单 1 列，字段集与新建表单一致） =================
INSERT IGNORE INTO `settings`.`cfg_biz_scene`
  (`id`, `app_code`, `biz_type`, `biz_name`, `form_schema`, `field_schema`, `table_bindings`,
   `perm_hint`, `source`, `sort`, `deleted`, `created_at`, `updated_at`, `subject_field`, `biz_id_kind`)
VALUES
  (9331, 'wiki', 'wiki.article.publish', '知识发布审批',
   '[{"code":"articleId","name":"知识ID","dataType":"STRING"},{"code":"no","name":"知识编号","dataType":"STRING"},{"code":"title","name":"标题","dataType":"STRING"},{"code":"summary","name":"摘要","dataType":"STRING"},{"code":"category","name":"分类","dataType":"STRING"},{"code":"visibility","name":"可见范围","dataType":"STRING"},{"code":"orgCode","name":"归属组织","dataType":"STRING"},{"code":"contentType","name":"内容形式","dataType":"STRING"},{"code":"authorName","name":"作者","dataType":"STRING"},{"code":"ownerDept","name":"归属部门","dataType":"STRING"},{"code":"operatorType","name":"操作类型","dataType":"STRING"}]',
   '[{"code":"no","name":"知识编号","source":"FORM","format":"text"},{"code":"title","name":"标题","source":"FORM","format":"text"},{"code":"summary","name":"摘要","source":"FORM","format":"text"},{"code":"category","name":"分类","source":"FORM","format":"text"},{"code":"visibility","name":"可见范围","source":"FORM","format":"text"},{"code":"contentType","name":"内容形式","source":"FORM","format":"text"},{"code":"authorName","name":"作者","source":"FORM","format":"text"},{"code":"ownerDept","name":"归属部门","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]',
   '{"appCode":"wiki","subjectKey":"authorId","tables":[{"table":"wiki_article","label":"知识条目","main":true,"mode":"MAIN_ROW"}]}',
   '知识库', 'REGISTER', 31, 0, NOW(), NOW(), 'authorId', 'DOC'),
  (9332, 'wiki', 'wiki.article.offline', '知识下线审批',
   '[{"code":"articleId","name":"知识ID","dataType":"STRING"},{"code":"no","name":"知识编号","dataType":"STRING"},{"code":"title","name":"标题","dataType":"STRING"},{"code":"summary","name":"摘要","dataType":"STRING"},{"code":"category","name":"分类","dataType":"STRING"},{"code":"visibility","name":"可见范围","dataType":"STRING"},{"code":"orgCode","name":"归属组织","dataType":"STRING"},{"code":"contentType","name":"内容形式","dataType":"STRING"},{"code":"authorName","name":"作者","dataType":"STRING"},{"code":"ownerDept","name":"归属部门","dataType":"STRING"},{"code":"operatorType","name":"操作类型","dataType":"STRING"}]',
   '[{"code":"no","name":"知识编号","source":"FORM","format":"text"},{"code":"title","name":"标题","source":"FORM","format":"text"},{"code":"summary","name":"摘要","source":"FORM","format":"text"},{"code":"category","name":"分类","source":"FORM","format":"text"},{"code":"visibility","name":"可见范围","source":"FORM","format":"text"},{"code":"contentType","name":"内容形式","source":"FORM","format":"text"},{"code":"authorName","name":"作者","source":"FORM","format":"text"},{"code":"ownerDept","name":"归属部门","source":"FORM","format":"text"},{"code":"submitter","name":"提交人","source":"SYSTEM","format":"text"}]',
   '{"appCode":"wiki","subjectKey":"authorId","tables":[{"table":"wiki_article","label":"知识条目","main":true,"mode":"MAIN_ROW"}]}',
   '知识库', 'REGISTER', 32, 0, NOW(), NOW(), 'authorId', 'DOC');

INSERT IGNORE INTO `settings`.`cfg_approval_template`
  (`id`, `code`, `name`, `app_code`, `biz_type`, `biz_name`, `enabled`, `version`, `remark`, `deleted`, `created_at`, `updated_at`)
VALUES
  (90310,'wiki_article_publish_default','知识发布审批流程','wiki','wiki.article.publish','知识发布',1,1,'申请人所在部门负责人审批；本人为负责人则逐级上溯，到顶回退本人',0,NOW(),NOW()),
  (90311,'wiki_article_offline_default','知识下线审批流程','wiki','wiki.article.offline','知识下线',1,1,'申请人所在部门负责人审批；本人为负责人则逐级上溯，到顶回退本人',0,NOW(),NOW());

INSERT IGNORE INTO `settings`.`cfg_approval_step`
  (`id`, `template_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `reject_action`,
   `deleted`, `created_at`, `updated_at`, `parent_node_id`, `branch_path`, `depth`, `ui_kind`, `sla_hours`)
VALUES
  (91610,90310,1,'部门负责人审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24),
  (91611,90311,1,'部门负责人审批','','','END',0,NOW(),NOW(),NULL,'',0,'APPROVER',24);

INSERT IGNORE INTO `settings`.`cfg_approval_node`
  (`id`, `template_id`, `step_id`, `seq`, `name`, `condition_expr`, `condition_desc`, `approvers`,
   `approve_mode`, `allow_self`, `skip_same`, `on_empty`, `timeout_hours`, `deleted`,
   `created_at`, `updated_at`, `is_fallback`, `child_chain`)
VALUES
  (92610,90310,91610,1,'申请人部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0,"toRoot":false}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0),
  (92611,90311,91611,1,'申请人部门负责人','','','[{"type":"ORG_LEADER","source":"FIELD:dept:ORG","levelOffset":0,"toRoot":false}]','ANY',0,1,'BLOCK',NULL,0,NOW(),NOW(),0,0);

INSERT IGNORE INTO `settings`.`cfg_approval_page`
  (`id`, `template_id`, `view`, `render_mode`, `config`, `route_path`, `version`, `deleted`, `created_at`, `updated_at`)
VALUES
  (93610,90310,'APPROVAL','SECTIONS',
   '{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {applicantName}","tipExpr":"","sections":[{"key":"article","title":"知识信息","columns":1,"emphasis":true,"fields":[{"key":"no","label":"知识编号","source":"FORM","format":"text","span":1},{"key":"title","label":"标题","source":"FORM","format":"text","span":1},{"key":"summary","label":"摘要","source":"FORM","format":"text","span":1},{"key":"category","label":"分类","source":"FORM","format":"text","span":1},{"key":"visibility","label":"可见范围","source":"FORM","format":"text","span":1},{"key":"contentType","label":"内容形式","source":"FORM","format":"text","span":1},{"key":"authorName","label":"作者","source":"FORM","format":"text","span":1},{"key":"ownerDept","label":"归属部门","source":"FORM","format":"text","span":1},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text","span":1}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}',
   '',1,0,NOW(),NOW()),
  (93611,90311,'APPROVAL','SECTIONS',
   '{"renderMode":"SECTIONS","width":"M","titleTpl":"{bizName} · {applicantName}","tipExpr":"","sections":[{"key":"article","title":"知识信息","columns":1,"emphasis":true,"fields":[{"key":"no","label":"知识编号","source":"FORM","format":"text","span":1},{"key":"title","label":"标题","source":"FORM","format":"text","span":1},{"key":"summary","label":"摘要","source":"FORM","format":"text","span":1},{"key":"category","label":"分类","source":"FORM","format":"text","span":1},{"key":"visibility","label":"可见范围","source":"FORM","format":"text","span":1},{"key":"contentType","label":"内容形式","source":"FORM","format":"text","span":1},{"key":"authorName","label":"作者","source":"FORM","format":"text","span":1},{"key":"ownerDept","label":"归属部门","source":"FORM","format":"text","span":1},{"key":"submitter","label":"提交人","source":"SYSTEM","format":"text","span":1}]}],"actions":["APPROVE","REJECT","TRANSFER","ADD_SIGN","VIEW_LOG"]}',
   '',1,0,NOW(),NOW());

-- ================= 校验输出 =================
SELECT 'wiki_application' label, COUNT(*) cnt FROM `sso_ms`.`sso_application` WHERE code='wiki' AND deleted=0
UNION ALL SELECT 'wiki_permission', COUNT(*) FROM `sso_ms`.`sso_permission` WHERE app_code='wiki' AND deleted=0
UNION ALL SELECT 'wiki_code_rule', COUNT(*) FROM `settings`.`cfg_code_rule` WHERE app_code='wiki' AND deleted=0
UNION ALL SELECT 'wiki_approval_template', COUNT(*) FROM `settings`.`cfg_approval_template` WHERE app_code='wiki' AND deleted=0
UNION ALL SELECT 'wiki_approval_page', COUNT(*) FROM `settings`.`cfg_approval_page` p JOIN `settings`.`cfg_approval_template` t ON t.id=p.template_id WHERE t.app_code='wiki' AND p.deleted=0
UNION ALL SELECT 'wiki_file_policy', COUNT(*) FROM `polaris_file`.`file_storage_policy` WHERE biz_type='wiki_attachment';
