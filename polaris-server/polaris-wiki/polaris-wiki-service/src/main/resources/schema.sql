-- 知识库本地初始化脚本：生产由 deploy/sql/131-wiki-init.sql 手工执行（sql.init.mode=never）
CREATE TABLE IF NOT EXISTS `wiki_article` (
  `id` bigint NOT NULL,
  `no` varchar(32) NOT NULL COMMENT 'KB-yyyy-XXXXXX',
  `title` varchar(200) NOT NULL,
  `summary` varchar(500) DEFAULT '',
  `content` longtext,
  `content_type` varchar(20) NOT NULL DEFAULT 'RICH_TEXT',
  `file_ids` varchar(1000) DEFAULT '',
  `category` varchar(50) DEFAULT '',
  `tags` varchar(500) DEFAULT '',
  `visibility` varchar(20) NOT NULL DEFAULT 'PUBLIC',
  `specified_orgs` varchar(1000) DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `space_name` varchar(100) DEFAULT '',
  `owner_dept` varchar(100) DEFAULT '',
  `author_id` varchar(64) DEFAULT '',
  `author_name` varchar(64) DEFAULT '',
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT',
  `dir_id` bigint DEFAULT NULL,
  `view_count` int NOT NULL DEFAULT 0,
  `like_count` int NOT NULL DEFAULT 0,
  `favorite_count` int NOT NULL DEFAULT 0,
  `version` int NOT NULL DEFAULT 1,
  `top_flag` tinyint NOT NULL DEFAULT 0,
  `published_at` datetime DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_article_no` (`no`,`deleted`),
  KEY `idx_wiki_article_org` (`org_code`,`deleted`),
  KEY `idx_wiki_article_dir` (`dir_id`,`deleted`),
  KEY `idx_wiki_article_status` (`status`,`visibility`,`deleted`),
  KEY `idx_wiki_article_vis_updated` (`visibility`,`status`,`updated_at`,`deleted`),
  KEY `idx_wiki_article_vis_views` (`visibility`,`status`,`view_count`,`deleted`),
  KEY `idx_wiki_article_vis_org` (`visibility`,`status`,`org_code`,`deleted`),
  KEY `idx_wiki_article_status_created` (`status`,`created_at`,`deleted`),
  KEY `idx_wiki_article_dir_updated` (`dir_id`,`visibility`,`status`,`updated_at`,`deleted`),
  KEY `idx_wiki_article_category_status` (`category`,`visibility`,`status`,`deleted`),
  KEY `idx_wiki_article_author` (`author_name`,`owner_dept`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识条目';

CREATE TABLE IF NOT EXISTS `wiki_dir` (
  `id` bigint NOT NULL,
  `parent_id` bigint DEFAULT NULL,
  `name` varchar(100) NOT NULL,
  `creator_id` varchar(64) NOT NULL DEFAULT '',
  `creator_name` varchar(64) DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_dir_parent` (`parent_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公开知识自建目录';

CREATE TABLE IF NOT EXISTS `wiki_template` (
  `id` bigint NOT NULL,
  `name` varchar(100) NOT NULL,
  `category` varchar(50) NOT NULL,
  `fields_json` text,
  `used_count` int NOT NULL DEFAULT 0,
  `enabled` tinyint NOT NULL DEFAULT 1,
  `owner_name` varchar(64) DEFAULT '',
  `description` varchar(500) DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_template_name` (`name`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识模板';

CREATE TABLE IF NOT EXISTS `wiki_article_version` (
  `id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  `version` int NOT NULL,
  `content_snapshot` longtext,
  `summary_snapshot` varchar(500) DEFAULT '',
  `editor_name` varchar(64) DEFAULT '',
  `change_note` varchar(500) DEFAULT '',
  `source` varchar(20) DEFAULT 'MANUAL',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_version_article` (`article_id`,`version`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识版本快照';

CREATE TABLE IF NOT EXISTS `wiki_topic` (
  `id` bigint NOT NULL,
  `no` varchar(32) NOT NULL,
  `name` varchar(100) NOT NULL,
  `description` varchar(500) DEFAULT '',
  `owner_name` varchar(64) DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `article_count` int NOT NULL DEFAULT 0,
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_topic_no` (`no`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='专题专辑（P1）';

CREATE TABLE IF NOT EXISTS `wiki_topic_article` (
  `id` bigint NOT NULL,
  `topic_id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  `sort` int NOT NULL DEFAULT 0,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_topic_article` (`topic_id`,`sort`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='专题文章关联（P1）';

CREATE TABLE IF NOT EXISTS `wiki_comment` (
  `id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  `author_name` varchar(64) DEFAULT '',
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `content` varchar(1000) NOT NULL,
  `likes` int NOT NULL DEFAULT 0,
  `status` varchar(20) NOT NULL DEFAULT 'NORMAL',
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_wiki_comment_article` (`article_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识评论（P1）';

CREATE TABLE IF NOT EXISTS `wiki_favorite` (
  `id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  `account_id` bigint NOT NULL,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_favorite` (`article_id`,`account_id`,`deleted`),
  KEY `idx_wiki_favorite_account` (`account_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识收藏（P1）';

CREATE TABLE IF NOT EXISTS `wiki_like` (
  `id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  `account_id` bigint NOT NULL,
  `org_code` varchar(64) NOT NULL DEFAULT '',
  `created_at` datetime DEFAULT NULL,
  `updated_at` datetime DEFAULT NULL,
  `deleted` tinyint NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wiki_like` (`article_id`,`account_id`,`deleted`),
  KEY `idx_wiki_like_account` (`account_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点赞（P1）';
