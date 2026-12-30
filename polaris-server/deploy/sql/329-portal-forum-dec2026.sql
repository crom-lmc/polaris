-- 329: 12 月门户文章与论坛互动记录支撑表（幂等）
CREATE TABLE IF NOT EXISTS `cms`.`cms_article_like` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `article_id` bigint(20) NOT NULL COMMENT '文章ID',
  `account_id` bigint(20) NOT NULL COMMENT '点赞账号ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_article_like` (`article_id`,`account_id`),
  KEY `idx_account` (`account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门户文章点赞唯一记录';

CREATE TABLE IF NOT EXISTS `cms`.`cms_article_view` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `article_id` bigint(20) NOT NULL COMMENT '文章ID',
  `account_id` bigint(20) NOT NULL DEFAULT 0 COMMENT '浏览账号ID，0=匿名',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '浏览时间',
  PRIMARY KEY (`id`),
  KEY `idx_article_time` (`article_id`,`created_at`),
  KEY `idx_account` (`account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='门户文章浏览明细';

CREATE TABLE IF NOT EXISTS `forum`.`forum_view` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `thread_id` bigint(20) NOT NULL COMMENT '帖子ID',
  `account_id` bigint(20) NOT NULL DEFAULT 0 COMMENT '浏览账号ID，0=匿名',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '浏览时间',
  PRIMARY KEY (`id`),
  KEY `idx_thread_time` (`thread_id`,`created_at`),
  KEY `idx_account` (`account_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='论坛帖子浏览明细';

-- 文章冗余计数（与记录表一致，列表/详情直接读取）；MySQL 5.7 用动态语句保证幂等
SET @add_likes = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA='cms' AND TABLE_NAME='cms_article' AND COLUMN_NAME='likes_count'),
  'SELECT 1',
  'ALTER TABLE `cms`.`cms_article` ADD COLUMN `likes_count` int(11) NOT NULL DEFAULT 0 COMMENT ''点赞数'''
);
PREPARE stmt FROM @add_likes;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @add_views = IF(
  EXISTS(SELECT 1 FROM information_schema.COLUMNS
         WHERE TABLE_SCHEMA='cms' AND TABLE_NAME='cms_article' AND COLUMN_NAME='views_count'),
  'SELECT 1',
  'ALTER TABLE `cms`.`cms_article` ADD COLUMN `views_count` int(11) NOT NULL DEFAULT 0 COMMENT ''浏览数'''
);
PREPARE stmt FROM @add_views;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
