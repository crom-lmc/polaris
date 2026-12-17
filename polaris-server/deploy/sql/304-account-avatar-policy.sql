-- 账号头像存储策略。
-- 全端（后台 Web 顶栏 / 论坛 / App）统一头像存 sso_account.avatar_url，
-- 头像图片文件走统一文件服务 PUBLIC 存储，上传后注册 /api/file/legacy/avatar 稳定别名，
-- 浏览器经网关 file 路由匿名读取（与 forum 正文插图同款，已生产验证）。
-- 执行库：polaris_file（106 MySQL 10.2.0.7，file 服务 209 连此库）。
-- 幂等：固定 ID + INSERT IGNORE + biz_type 唯一键，重复执行不产生重复行、不覆盖人工修改。

CREATE TABLE IF NOT EXISTS `polaris_file`.`bak_304_file_storage_policy` AS SELECT * FROM `polaris_file`.`file_storage_policy`;

INSERT IGNORE INTO `polaris_file`.`file_storage_policy`
  (`id`,`biz_type`,`biz_name`,`max_size_mb`,`allowed_ext`,`default_visibility`,`force_private`,`quota_gb`,`ttl_days`,`enabled`,`remark`,`created_at`)
VALUES
  (9200000000000000014,'account_avatar','账号头像',5,
   'jpg,jpeg,png,gif,webp','PUBLIC',0,0,0,1,
   '全端统一账号头像，公开可读；上传后注册 legacy 稳定别名长期访问',NOW());

SELECT biz_type, biz_name, max_size_mb, allowed_ext, default_visibility, force_private, enabled
FROM `polaris_file`.`file_storage_policy`
WHERE biz_type = 'account_avatar';
