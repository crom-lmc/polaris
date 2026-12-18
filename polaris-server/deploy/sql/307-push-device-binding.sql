-- 307-push-device-binding.sql
-- 系统通知（方案B：uni-push 在线推送）：用户 ↔ 设备 clientId 绑定表。
-- App 端登录后 uni.getPushClientId() 拿到 cid，调 /api/settings/push/bind 上报；
-- 后端发站内通知时按 accountId 查本表，向所有有效 cid 推送系统通知栏消息。
-- 同一账号可绑多设备（手机+平板），推送覆盖全部 status=1 的 clientId。

CREATE TABLE IF NOT EXISTS settings.sys_push_device (
  `id`           BIGINT       NOT NULL COMMENT '雪花ID',
  `account_id`   BIGINT       NOT NULL COMMENT '用户 accountId',
  `client_id`    VARCHAR(128) NOT NULL COMMENT 'uni-push clientId（个推 cid）',
  `platform`     VARCHAR(16)  NOT NULL COMMENT 'android / ios',
  `device_id`    VARCHAR(128)          DEFAULT NULL COMMENT '设备标识，多端去重',
  `status`       TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0解绑',
  `last_seen_at` DATETIME              DEFAULT NULL COMMENT '最近上报时间',
  `created_at`   DATETIME              DEFAULT NULL,
  `updated_at`   DATETIME              DEFAULT NULL,
  `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_client` (`client_id`),
  KEY `idx_account` (`account_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='推送设备绑定';

-- 验证
SELECT COUNT(*) AS tables_ok FROM information_schema.tables
WHERE table_schema = 'settings' AND table_name = 'sys_push_device';
