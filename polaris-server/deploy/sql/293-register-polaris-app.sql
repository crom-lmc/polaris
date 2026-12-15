-- ============================================================
-- 293 注册移动 App 独立应用编码 polaris-app（隐藏但可授权）
-- 配套 App 基础设施阶段 A / 方案文档 4.6 节：
--   - sso_application 增加 show_in_my_apps 字段（1 显示 / 0 隐藏）
--   - 注册 polaris-app：OAuth2 公开客户端，回调 polaris://oauth/callback
--   - show_in_my_apps=0 → 不出现在「我的应用」磁贴与各类分配/归属下拉
--   - 授权走 OAuth 公开客户端特例（AuthProperties.oauthPublicClient），不依赖 sso_account_app
-- 幂等：列/索引存在则跳过；应用记录 SELECT 校验后 INSERT。
-- 目标库：sso_ms（sso_application 所在库）。
-- ============================================================
SET NAMES utf8mb4;

-- 1) sso_application 增加 show_in_my_apps 列（默认 1，存量应用保持可见）
SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sso_application'
    AND COLUMN_NAME = 'show_in_my_apps'
);
SET @sql_add = IF(@col_exists = 0,
  'ALTER TABLE `sso_application` ADD COLUMN `show_in_my_apps` tinyint(4) NOT NULL DEFAULT ''1'' COMMENT ''是否在展示层可见：1显示/0隐藏（公开客户端设0）'' AFTER `sort`',
  'SELECT 1');
PREPARE stmt_add FROM @sql_add;
EXECUTE stmt_add;
DEALLOCATE PREPARE stmt_add;

-- 2) 存量数据显式回填 1（NULL 不会被建表语句产生，但兜底）
UPDATE `sso_application` SET `show_in_my_apps` = 1 WHERE `show_in_my_apps` IS NULL;

-- 3) 注册 polaris-app（不存在才插入）；app_secret 公开客户端不用，给固定占位串
INSERT INTO `sso_application`
  (`id`, `code`, `name`, `app_type`, `base_url`, `app_secret`, `icon`, `remark`,
   `status`, `sort`, `show_in_my_apps`, `redirect_uri`, `created_at`, `updated_at`, `deleted`)
SELECT
  2116402450774585399, 'polaris-app', '北极星·移动客户端', 'MOBILE',
  'polaris://', 'PUBLIC_CLIENT_NO_SECRET', '/icons/app.svg',
  '跨平台移动 App（Flutter）OAuth 公开客户端，隐藏不展示，凭 PKCE 授权',
  1, 999, 0, 'polaris://oauth/callback', NOW(), NOW(), 0
WHERE NOT EXISTS (SELECT 1 FROM `sso_application` WHERE `code` = 'polaris-app');

-- 4) 幂等更新关键字段（重复执行时纠偏）
UPDATE `sso_application`
   SET `name` = '北极星·移动客户端',
       `app_type` = 'MOBILE',
       `base_url` = 'polaris://',
       `redirect_uri` = 'polaris://oauth/callback',
       `show_in_my_apps` = 0,
       `status` = 1,
       `updated_at` = NOW()
 WHERE `code` = 'polaris-app';

-- 5) 注意：不给任何账号授权 polaris-app（不写 sso_account_app），
--    它靠 AuthProperties.oauthPublicClient 特例放行；因此不会出现在任何人的我的应用。

-- 6) 核对
SELECT id, code, name, app_type, status, show_in_my_apps, redirect_uri
  FROM `sso_application` WHERE `code` = 'polaris-app';
SELECT COUNT(*) AS visible_apps FROM `sso_application`
 WHERE `status` = 1 AND (`show_in_my_apps` IS NULL OR `show_in_my_apps` <> 0);
